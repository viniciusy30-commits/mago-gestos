package com.magogestos.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.math.hypot
import kotlin.math.sqrt

class Rastreador(private val c: Context, private val visto: (String, Boolean) -> Unit, private val esmagar: () -> Unit,
                 private val corte: (Float, Float) -> Unit) : ImageAnalysis.Analyzer {
    private var mao: HandLandmarker? = null
    @Volatile private var usarGpu = true
    @Volatile private var trocar = false
    private var ultimoQuadro = 0L

    private val esticado = BooleanArray(4)
    private var poseDesde = 0L
    private var abertaDesde = 0L
    private var abertoAte = 0L
    private var armadoAte = 0L
    private var pausaAte = 0L
    private var vistoEm = 0L
    private val rastro = ArrayDeque<Triple<Long, Float, Float>>()
    private var parcialX = 0f
    private var parcialY = 0f
    private var tamanho = 0.15f

    private fun criar(gpu: Boolean) = HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task")
            .setDelegate(if (gpu) Delegate.GPU else Delegate.CPU).build())
        .setRunningMode(RunningMode.LIVE_STREAM).setNumHands(1)
        .setMinHandDetectionConfidence(0.3f).setMinHandPresenceConfidence(0.3f).setMinTrackingConfidence(0.3f)
        .setResultListener { r, img -> ler(r, img) }
        .setErrorListener { if (usarGpu) { usarGpu = false; trocar = true } }
        .build())

    override fun analyze(img: ImageProxy) {
        val giro = Matrix().apply { postRotate(img.imageInfo.rotationDegrees.toFloat()) }
        val b = img.toBitmap()
        img.close()
        val foto = Bitmap.createBitmap(b, 0, 0, b.width, b.height, giro, true)
        if (trocar) { trocar = false; mao?.close(); mao = null }
        if (mao == null) mao = try { criar(usarGpu) } catch (e: Exception) { usarGpu = false; criar(false) }
        val m = mao ?: return
        val t = maxOf(SystemClock.uptimeMillis(), ultimoQuadro + 1)
        ultimoQuadro = t
        m.detectAsync(BitmapImageBuilder(foto).build(), t)
    }

    private fun ler(r: HandLandmarkerResult, imagem: MPImage) {
        val t = r.timestampMs()
        val l = r.landmarks().firstOrNull()
        val w = r.worldLandmarks().firstOrNull()
        if (l == null || w == null) {
            // a mão borrou no meio do golpe: vale o movimento que já foi visto
            if (t < armadoAte && t - vistoEm < 200 && hypot(parcialX, parcialY) > tamanho * 0.45f) cortar(t, parcialX, parcialY)
            return
        }
        vistoEm = t
        val prop = imagem.width.toFloat() / imagem.height
        val xs = l.map { it.x() * prop }
        val ys = l.map { it.y() }

        // dobra de cada dedo pelo ângulo em 3D, com folga para não ficar piscando
        fun reto(mcp: Int): Float {
            val ax = w[mcp + 1].x() - w[mcp].x(); val ay = w[mcp + 1].y() - w[mcp].y(); val az = w[mcp + 1].z() - w[mcp].z()
            val bx = w[mcp + 3].x() - w[mcp + 1].x(); val by = w[mcp + 3].y() - w[mcp + 1].y(); val bz = w[mcp + 3].z() - w[mcp + 1].z()
            return (ax * bx + ay * by + az * bz) / (sqrt((ax * ax + ay * ay + az * az) * (bx * bx + by * by + bz * bz)) + 1e-6f)
        }
        for (i in 0..3) esticado[i] = reto(5 + i * 4) > if (esticado[i]) 0.35f else 0.65f

        // abrir a mão e fechar = esmagar
        if (esticado.all { it }) {
            if (abertaDesde == 0L) abertaDesde = t
            if (t - abertaDesde >= 90) abertoAte = t + 1200
        } else abertaDesde = 0
        if (t < abertoAte && t > pausaAte && esticado.count { it } <= 1 && !(esticado[0] && esticado[1])) {
            esmagar()
            abertoAte = 0; armadoAte = 0; pausaAte = t + 900
        }

        if (esticado[0] && esticado[1] && !esticado[2] && !esticado[3] && ys[8] < ys[0]) {
            if (poseDesde == 0L) poseDesde = t
            if (t - poseDesde >= 60 && t > pausaAte) {
                if (t > armadoAte) rastro.clear()
                armadoAte = t + 1200
            }
        } else poseDesde = 0
        val armado = t < armadoAte

        fun img(i: Int, j: Int) = hypot(xs[i] - xs[j], ys[i] - ys[j])
        fun real(i: Int, j: Int) = hypot(w[i].x() - w[j].x(), w[i].y() - w[j].y())
        val escala = (img(0, 9) + img(5, 17)) / (real(0, 9) + real(5, 17) + 0.001f)
        val pontos = w.joinToString(",") { "${it.x()},${it.y()},${it.z()}" }
        visto("[$pontos,${l[0].x()},${l[0].y()},$escala]", armado)

        if (!armado) { rastro.clear(); parcialX = 0f; parcialY = 0f; return }
        rastro.addLast(Triple(t, xs[9], ys[9]))
        while (t - rastro.first().first > 400) rastro.removeFirst()
        tamanho = img(0, 9)
        val longe = rastro.maxByOrNull { hypot(xs[9] - it.second, ys[9] - it.third) } ?: return
        parcialX = xs[9] - longe.second
        parcialY = ys[9] - longe.third
        if (hypot(parcialX, parcialY) > maxOf(tamanho * 0.7f, 0.06f)) cortar(t, parcialX, parcialY)
    }

    private fun cortar(t: Long, dx: Float, dy: Float) {
        corte(dx, dy)
        rastro.clear(); parcialX = 0f; parcialY = 0f
        armadoAte = 0; poseDesde = 0; abertoAte = 0; pausaAte = t + 400
    }
}

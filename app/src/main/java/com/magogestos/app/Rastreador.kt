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
import kotlin.math.hypot

class Rastreador(c: Context, private val visto: (String, Boolean) -> Unit, private val corte: (Float, Float) -> Unit) : ImageAnalysis.Analyzer {
    private val mao = HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
        .setRunningMode(RunningMode.VIDEO).setNumHands(1)
        .setMinHandDetectionConfidence(0.3f).setMinHandPresenceConfidence(0.3f).setMinTrackingConfidence(0.3f).build())
    private var poses = 0
    private var armadoAte = 0L
    private var pausaAte = 0L
    private val rastro = ArrayDeque<Triple<Long, Float, Float>>()

    override fun analyze(img: ImageProxy) {
        val giro = Matrix().apply { postRotate(img.imageInfo.rotationDegrees.toFloat()) }
        val b = img.toBitmap()
        img.close()
        val foto = Bitmap.createBitmap(b, 0, 0, b.width, b.height, giro, true)
        val t = SystemClock.uptimeMillis()
        val l = mao.detectForVideo(BitmapImageBuilder(foto).build(), t).landmarks().firstOrNull() ?: return
        val prop = foto.width.toFloat() / foto.height
        // x espelhado, como num espelho
        val xs = l.map { (1 - it.x()) * prop }
        val ys = l.map { it.y() }
        poses = if (doisDedos(xs, ys)) poses + 1 else 0
        if (poses >= 2 && t > pausaAte) {
            if (t > armadoAte) rastro.clear()
            armadoAte = t + 1200
        }
        val armado = t < armadoAte
        visto(l.joinToString(",", "[", "]") { "${1 - it.x()},${it.y()}" }, armado)
        if (!armado) { rastro.clear(); return }
        // segue a base do dedo médio, mais estável que a ponta
        rastro.addLast(Triple(t, xs[9], ys[9]))
        while (t - rastro.first().first > 450) rastro.removeFirst()
        val tamanho = hypot(xs[9] - xs[0], ys[9] - ys[0])
        val longe = rastro.maxByOrNull { hypot(xs[9] - it.second, ys[9] - it.third) } ?: return
        val dx = xs[9] - longe.second
        val dy = ys[9] - longe.third
        if (hypot(dx, dy) > maxOf(tamanho * 0.8f, 0.07f)) {
            corte(dx, dy)
            rastro.clear(); armadoAte = 0; poses = 0; pausaAte = t + 450
        }
    }

    private fun doisDedos(x: List<Float>, y: List<Float>): Boolean {
        fun dist(i: Int) = hypot(x[i] - x[0], y[i] - y[0])
        val indicador = dist(8) > dist(6) * 1.08f
        val medio = dist(12) > dist(10) * 1.08f
        val anelar = dist(16) < dist(12) * 0.82f
        val minimo = dist(20) < dist(12) * 0.82f
        return indicador && medio && anelar && minimo && y[8] < y[0] && y[12] < y[0]
    }
}

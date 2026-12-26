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

class Rastreador(c: Context, private val corte: (Float, Float) -> Unit) : ImageAnalysis.Analyzer {
    private val mao = HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
        .setRunningMode(RunningMode.VIDEO).setNumHands(1).build())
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
        if (t < pausaAte) return
        if (doisDedos(l)) armadoAte = t + 600
        if (t > armadoAte) { rastro.clear(); return }
        // espelha o x (câmera frontal) e corrige a proporção da imagem
        val x = -l[8].x() * foto.width / foto.height
        val y = l[8].y()
        rastro.addLast(Triple(t, x, y))
        while (t - rastro.first().first > 300) rastro.removeFirst()
        val dx = x - rastro.first().second
        val dy = y - rastro.first().third
        if (hypot(dx, dy) > 0.22f) {
            corte(dx, dy)
            rastro.clear(); armadoAte = 0; pausaAte = t + 700
        }
    }

    private fun doisDedos(l: List<NormalizedLandmark>): Boolean {
        fun dist(i: Int) = hypot(l[i].x() - l[0].x(), l[i].y() - l[0].y())
        val d = listOf(8, 12, 16, 20).map { dist(it) > dist(it - 2) * 1.1f }
        return d[0] && d[1] && !d[2] && !d[3] && l[8].y() < l[5].y()
    }
}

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
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import kotlin.math.hypot

class Rastreador(c: Context, private val olhar: (Float) -> Unit, private val gesto: (Magia) -> Unit) : ImageAnalysis.Analyzer {
    private fun base(n: String) = BaseOptions.builder().setModelAssetPath(n).build()
    private val mao = HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder()
        .setBaseOptions(base("hand_landmarker.task")).setRunningMode(RunningMode.VIDEO).setNumHands(1).build())
    private val rosto = FaceLandmarker.createFromOptions(c, FaceLandmarker.FaceLandmarkerOptions.builder()
        .setBaseOptions(base("face_landmarker.task")).setRunningMode(RunningMode.VIDEO).setNumFaces(1).build())

    @Volatile var zero: Float? = null
    private var vezMao = false
    private var atual: Magia? = null
    private var desde = 0L
    private var disparou = false

    override fun analyze(img: ImageProxy) {
        val giro = Matrix().apply { postRotate(img.imageInfo.rotationDegrees.toFloat()) }
        val b = img.toBitmap()
        img.close()
        val mp = BitmapImageBuilder(Bitmap.createBitmap(b, 0, 0, b.width, b.height, giro, true)).build()
        val t = SystemClock.uptimeMillis()
        vezMao = !vezMao
        if (vezMao) {
            val m = mao.detectForVideo(mp, t).landmarks().firstOrNull()?.let { ler(it) }
            if (m != atual) { atual = m; desde = t; disparou = false }
            if (m != null && !disparou && t - desde > 250) { disparou = true; gesto(m) }
        } else {
            val r = rosto.detectForVideo(mp, t).faceLandmarks().firstOrNull() ?: return
            // posição do nariz entre as duas bochechas
            val d = (r[1].x() - (r[234].x() + r[454].x()) / 2) / (r[454].x() - r[234].x())
            val z = zero ?: d.also { zero = it }
            olhar((-(d - z) * 5f).coerceIn(-1.5f, 1.5f))
        }
    }

    private fun ler(l: List<NormalizedLandmark>): Magia? {
        fun dist(i: Int) = hypot(l[i].x() - l[0].x(), l[i].y() - l[0].y())
        val d = listOf(8, 12, 16, 20).map { dist(it) > dist(it - 2) * 1.1f }
        return when {
            d.none { it } -> Magia.FOGO
            d.all { it } -> Magia.GELO
            d[0] && d[1] && !d[2] && !d[3] -> Magia.RAIO
            else -> null
        }
    }
}

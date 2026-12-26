package com.magogestos.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var jogo: JogoView
    private val fila = Executors.newSingleThreadExecutor()
    private val pedir = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) ligar() else jogo.status = "Libere a câmera nas configurações do Android"
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        jogo = JogoView(this)
        val botao = MaterialButton(this).apply { text = "Configurações"; setOnClickListener { config() } }
        setContentView(FrameLayout(this).apply {
            addView(jogo)
            addView(botao, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(24, 24, 24, 24) })
        })
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) ligar()
        else pedir.launch(Manifest.permission.CAMERA)
        novidades()
        Updater.autoCheck(this)
    }

    @androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
    private fun ligar() {
        val futuro = ProcessCameraProvider.getInstance(this)
        futuro.addListener({
            try {
                val r = Rastreador(this, { p, a -> runOnUiThread { jogo.mao(p, a) } }, { runOnUiThread { jogo.esmagar() } }) { dx, dy -> runOnUiThread { jogo.cortar(dx, dy) } }
                @Suppress("DEPRECATION")
                val molde = ImageAnalysis.Builder().setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetResolution(android.util.Size(480, 640)).setOutputImageRotationEnabled(true)
                // pede 30 quadros por segundo mesmo com pouca luz (menos borrão e atraso)
                androidx.camera.camera2.interop.Camera2Interop.Extender(molde).setCaptureRequestOption(
                    android.hardware.camera2.CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, android.util.Range(30, 30))
                val analise = molde.build()
                analise.setAnalyzer(fila, r)
                futuro.get().bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analise)
                jogo.status = "Dois dedos: corte. Abra a mão e feche: esmague."
            } catch (e: Exception) { jogo.status = "Erro na câmera: ${e.message}" }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun config() {
        AlertDialog.Builder(this).setTitle("Configurações (versão ${packageManager.getPackageInfo(packageName, 0).versionName})")
            .setItems(arrayOf("Verificar atualização")) { _, _ ->
                Updater.check(this, true)
            }.show()
    }

    private fun novidades() {
        val t = assets.open("novidades.txt").bufferedReader().readText()
        val secao = t.trim().split("\n#id ")[0].lines()
        val id = secao[0]
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        val antigo = prefs.getString("novidade", null)
        prefs.edit().putString("novidade", id).apply()
        if (antigo == null || antigo == id) return
        AlertDialog.Builder(this).setTitle(secao[1].removePrefix("#titulo "))
            .setMessage(secao.drop(2).joinToString("\n")).setPositiveButton("Legal", null).show()
    }
}

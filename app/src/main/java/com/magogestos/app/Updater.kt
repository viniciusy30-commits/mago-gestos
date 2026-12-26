package com.magogestos.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object Updater {
    private const val REPO = "viniciusy30-commits/mago-gestos"

    fun autoCheck(a: AppCompatActivity) {
        val p = a.getSharedPreferences("app", 0)
        if (System.currentTimeMillis() - p.getLong("checado", 0) > 6 * 3600_000L) check(a, false)
    }

    private fun abrir(u: String) = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000 }
    private fun aviso(a: AppCompatActivity, s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()

    fun check(a: AppCompatActivity, manual: Boolean) {
        if (manual) aviso(a, "Procurando atualização…")
        thread {
            try {
                val j = JSONObject(abrir("https://api.github.com/repos/$REPO/releases/latest").inputStream.bufferedReader().readText())
                val v = j.getString("tag_name").removePrefix("v").toInt()
                val assets = j.getJSONArray("assets")
                val url = (0 until assets.length()).map { assets.getJSONObject(it).getString("browser_download_url") }.first { it.endsWith(".apk") }
                a.getSharedPreferences("app", 0).edit().putLong("checado", System.currentTimeMillis()).apply()
                @Suppress("DEPRECATION")
                val atual = a.packageManager.getPackageInfo(a.packageName, 0).versionCode
                a.runOnUiThread {
                    if (a.isFinishing) return@runOnUiThread
                    if (v > atual) AlertDialog.Builder(a).setTitle("Nova versão disponível").setMessage("Versão 1.$v")
                        .setPositiveButton("Atualizar") { _, _ -> baixar(a, url) }.setNegativeButton("Depois", null).show()
                    else if (manual) aviso(a, "Você já está na versão mais nova")
                }
            } catch (e: Exception) {
                if (manual) a.runOnUiThread { aviso(a, "Não consegui verificar. Confira a internet e se já existe uma release.") }
            }
        }
    }

    private fun baixar(a: AppCompatActivity, url: String) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(a).setTitle("Permitir instalação")
                .setMessage("Libere \"Instalar apps desconhecidos\" para este app, volte e verifique a atualização de novo.")
                .setPositiveButton("Abrir") { _, _ ->
                    a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
                }.setNegativeButton("Depois", null).show()
            return
        }
        val barra = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { setPadding(48, 24, 48, 24) }
        val d = AlertDialog.Builder(a).setTitle("Baixando…").setView(barra).setCancelable(false).show()
        thread {
            try {
                val f = File(File(a.cacheDir, "updates").apply { mkdirs() }, "novo.apk")
                val c = abrir(url)
                val total = c.contentLength.coerceAtLeast(1)
                var lido = 0L
                c.inputStream.use { i -> f.outputStream().use { o ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = i.read(buf); if (n < 0) break
                        o.write(buf, 0, n); lido += n
                        barra.progress = (lido * 100 / total).toInt()
                    }
                } }
                a.runOnUiThread {
                    d.dismiss()
                    val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", f)
                    a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            } catch (e: Exception) { a.runOnUiThread { d.dismiss(); aviso(a, "Falha no download") } }
        }
    }
}

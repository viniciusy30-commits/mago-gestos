package com.magogestos.app

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*
import kotlin.random.Random

enum class Magia(val nome: String, val cor: Int) {
    FOGO("Fogo", 0xFFFF7A33.toInt()), RAIO("Raio", 0xFFFFE14A.toInt()), GELO("Gelo", 0xFF7FD8FF.toInt())
}

class JogoView(c: Context) : View(c) {
    var olhar = 0f
    var status = "Carregando câmera…"
    private var suave = 0f
    private var pontos = 0
    private var magia: Magia? = null
    private var inicio = 0L
    private val alvos = MutableList(5) { novo() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun novo() = Random.nextFloat() * 3f - 1.5f to Random.nextFloat() * .3f + .35f

    fun lancar(m: Magia) {
        magia = m; inicio = System.currentTimeMillis()
        // acerta o alvo mais perto da mira
        val i = alvos.indices.minByOrNull { abs(alvos[it].first - suave) } ?: return
        if (abs(alvos[i].first - suave) < .25f) { alvos[i] = novo(); pontos++ }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        suave += (olhar - suave) * .2f
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h, 0xFF0D0A24.toInt(), 0xFF3B2A6B.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        p.color = 0xFF17102F.toInt(); c.drawRect(0f, h * .7f, w, h, p)
        p.color = 0xFF2D2258.toInt()
        for (k in -8..8) {
            val x = w / 2 + (k * .4f - suave) * w * .7f
            c.drawRect(x - h * .03f, h * .25f, x + h * .03f, h * .7f, p)
        }
        val t = System.currentTimeMillis()
        alvos.forEachIndexed { i, (a, y) ->
            val x = w / 2 + (a - suave) * w * .7f
            val yy = h * y + sin(t / 400.0 + i).toFloat() * h * .03f
            p.color = 0x55B06BFF; c.drawCircle(x, yy, h * .09f, p)
            p.color = 0xFFB06BFF.toInt(); c.drawCircle(x, yy, h * .055f, p)
            p.color = Color.WHITE
            c.drawCircle(x - h * .02f, yy, h * .01f, p); c.drawCircle(x + h * .02f, yy, h * .01f, p)
        }
        magia?.let {
            val f = (t - inicio) / 350f
            if (f >= 1f) magia = null else {
                p.color = it.cor
                c.drawCircle(w / 2, h - (h * .55f) * f, h * .12f * (1f - f * .6f), p)
            }
        }
        p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = 4f
        c.drawCircle(w / 2, h * .48f, h * .04f, p)
        p.style = Paint.Style.FILL; p.textSize = h * .055f; p.textAlign = Paint.Align.LEFT
        c.drawText("Pontos: $pontos", h * .05f, h * .09f, p)
        p.textAlign = Paint.Align.CENTER
        c.drawText(status, w / 2, h * .94f, p)
        postInvalidateOnAnimation()
    }
}

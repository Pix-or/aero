package ru.aero.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

/** Сфера из точек; при активности вращается быстрее и пульсирует. */
class Sphere(c: Context, private val colors: IntArray) : View(c) {
    var active = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var a = 0f
    override fun onDraw(cv: Canvas) {
        a += if (active) 0.04f else 0.006f
        val pulse = if (active) 1f + 0.06f * sin(a * 6) else 1f
        val r = min(width, height) * 0.42f * pulse
        val n = 700
        for (i in 0 until n) {
            val y = 1f - 2f * (i + 0.5f) / n
            val q = sqrt(1f - y * y)
            val t = i * 2.39996f + a
            val z = sin(t) * q
            p.color = colors[i * colors.size / n]
            p.alpha = (80 + 150 * (z + 1) / 2).toInt()
            cv.drawCircle(width / 2f + cos(t) * q * r, height / 2f + y * r, 2.5f + 2.5f * (z + 1), p)
        }
        postInvalidateOnAnimation()
    }
}

/** Ваш логотип, окрашенный градиентом темы. */
class Logo(c: Context, private val colors: IntArray) : View(c) {
    private val mark = BitmapFactory.decodeResource(resources, R.drawable.mark)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    override fun onDraw(cv: Canvas) {
        val box = RectF(0f, 0f, width.toFloat(), height.toFloat())
        cv.saveLayer(box, null)
        cv.drawBitmap(mark, null, box, p)
        val g = Paint()
        g.shader = LinearGradient(0f, 0f, box.right, box.bottom, colors, null, Shader.TileMode.CLAMP)
        g.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        cv.drawRect(box, g)
        cv.restore()
    }
}

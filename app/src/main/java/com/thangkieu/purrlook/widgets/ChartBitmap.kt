package com.thangkieu.purrlook.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.thangkieu.purrlook.core.Chart

/**
 * Draws today's price line as a picture for the widget: blue when above yesterday's close, orange when below,
 * a soft fill under the line, a dashed line at yesterday's close and a dot on the latest price.
 * The middle shades read on both light and dark cards, so the picture doesn't depend on the theme.
 */
object ChartBitmap {
    const val UP = 0xFF1D5FD1.toInt()
    const val DOWN = 0xFFB44A00.toInt()
    const val FLAT = 0xFF8A969C.toInt()

    fun draw(points: List<Double>, previousClose: Double?, width: Int, height: Int, density: Float): Bitmap? {
        if (width < 20 || height < 16) return null
        val pad = 4f * density
        val plot = Chart.plot(points, previousClose, width.toFloat(), height.toFloat(), pad) ?: return null
        val color = when (plot.direction) {
            1 -> UP
            -1 -> DOWN
            else -> FLAT
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val line = Path()
        plot.xs.indices.forEach { i -> if (i == 0) line.moveTo(plot.xs[i], plot.ys[i]) else line.lineTo(plot.xs[i], plot.ys[i]) }

        val fill = Path(line).apply {
            lineTo(plot.xs.last(), height.toFloat())
            lineTo(plot.xs.first(), height.toFloat())
            close()
        }
        canvas.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), (color and 0x00FFFFFF) or 0x40000000, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        })

        plot.baseY?.let { y ->
            canvas.drawLine(0f, y, width.toFloat(), y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = FLAT
                alpha = 150
                strokeWidth = 1f * density
                pathEffect = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
            })
        }

        canvas.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        })
        canvas.drawCircle(plot.xs.last() - 1.5f * density, plot.ys.last(), 2.6f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        return bmp
    }
}

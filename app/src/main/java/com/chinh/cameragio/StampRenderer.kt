package com.chinh.cameragio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar
import kotlin.math.min

data class StampData(val time: String, val date: String, val dow: String, val addr: String) {
    companion object {
        private val DOW = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")
        fun now(addr: String): StampData {
            val c = Calendar.getInstance()
            fun p(n: Int) = n.toString().padStart(2, '0')
            return StampData(
                time = p(c.get(Calendar.HOUR_OF_DAY)) + ":" + p(c.get(Calendar.MINUTE)),
                date = "${p(c.get(Calendar.DAY_OF_MONTH))} Tháng ${c.get(Calendar.MONTH) + 1},${c.get(Calendar.YEAR)}",
                dow = DOW[c.get(Calendar.DAY_OF_WEEK) - 1],
                addr = addr
            )
        }
    }
}

/**
 * Vẽ dấu giờ kiểu Timemark: giờ to (Oswald), vạch vàng, ngày + thứ, địa chỉ (Roboto).
 * Dùng chung cho khung ngắm, ảnh chụp và video, nên ảnh lưu ra giống hệt màn hình.
 */
class StampRenderer(ctx: Context) {
    private val oswaldMedium: Typeface = ResourcesCompat.getFont(ctx, R.font.oswald_medium) ?: Typeface.DEFAULT_BOLD
    private val oswaldRegular: Typeface = ResourcesCompat.getFont(ctx, R.font.oswald_regular) ?: Typeface.DEFAULT
    private val roboto: Typeface = ResourcesCompat.getFont(ctx, R.font.roboto_regular) ?: Typeface.DEFAULT
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = Color.WHITE }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2B134.toInt() }

    fun draw(c: Canvas, w: Int, h: Int, d: StampData) {
        val base = min(w, h).toFloat()
        val u = base / 1080f * 100f
        val m = base * 0.04f
        text.setShadowLayer(u * 0.06f, 0f, u * 0.02f, 0x8C000000.toInt())

        var y = h - base * 0.043f - 0.1f * u
        if (d.addr.isNotBlank()) {
            text.typeface = roboto
            text.textSize = 0.38f * u
            val lines = wrap(d.addr, w - m * 2)
            for (i in lines.indices.reversed()) {
                c.drawText(lines[i], m, y, text)
                y -= 0.38f * u * 1.3f
            }
            y -= 0.2f * u
        } else {
            y -= 0.1f * u
        }

        val ts = 1.3f * u
        text.typeface = oswaldMedium
        text.textSize = ts
        val tw = text.measureText(d.time)
        c.drawText(d.time, m, y, text)

        val top = y - ts * 0.74f
        val bx = m + tw + 0.28f * u
        c.drawRect(bx, top, bx + 0.07f * u, y, bar)

        text.typeface = oswaldRegular
        text.textSize = 0.4f * u
        c.drawText(d.date, bx + 0.28f * u, top + 0.34f * u, text)
        c.drawText(d.dow, bx + 0.28f * u, y, text)
    }

    private fun wrap(s: String, maxW: Float): List<String> {
        val out = ArrayList<String>()
        for (par in s.split('\n')) {
            var line = ""
            for (word in par.split(' ')) {
                val t = if (line.isEmpty()) word else "$line $word"
                if (text.measureText(t) > maxW && line.isNotEmpty()) {
                    out.add(line); line = word
                } else line = t
            }
            if (line.isNotEmpty()) out.add(line)
        }
        return out
    }
}

package com.chinh.cameragio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/**
 * Nội dung một dấu giờ.
 * template: "time" = Thời gian & Vị trí, "checkin" = Vào ca (nhãn Điểm danh + giờ).
 * extras: các dòng thêm (Công ty, Họ tên, tùy chỉnh, Ghi chú). art: dòng kiểu chữ nghệ thuật.
 */
data class StampData(
    val time: String,
    val date: String,
    val dow: String,
    val dateNum: String,
    val addr: String,
    val extras: List<String> = emptyList(),
    val art: String = "",
    val template: String = "time",
    val badge: String = "Điểm danh",
    val color: Int = Color.WHITE,
    val note: String = "",              // Ghi chú: luôn nằm dưới cùng, có khung nền mờ
    val timeFont: String = "barlow:m"   // font số giờ "họ:độ đậm" (b = đậm, m = vừa, l = mảnh)
) {
    companion object {
        private val DOW = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")
        fun now(addr: String): StampData {
            val c = Calendar.getInstance()
            fun p(n: Int) = n.toString().padStart(2, '0')
            return StampData(
                time = p(c.get(Calendar.HOUR_OF_DAY)) + ":" + p(c.get(Calendar.MINUTE)),
                date = "${p(c.get(Calendar.DAY_OF_MONTH))} Tháng ${c.get(Calendar.MONTH) + 1},${c.get(Calendar.YEAR)}",
                dow = DOW[c.get(Calendar.DAY_OF_WEEK) - 1],
                dateNum = "${p(c.get(Calendar.DAY_OF_MONTH))}/${p(c.get(Calendar.MONTH) + 1)}/${c.get(Calendar.YEAR)}",
                addr = addr
            )
        }
    }
}

/**
 * Vẽ dấu giờ. Dùng chung cho khung ngắm, ảnh chụp và video, nên ảnh lưu ra giống hệt màn hình.
 * Mọi kích thước tính theo u = (cạnh ngắn / 1080) * 100, nên ảnh to hay nhỏ đều cùng tỉ lệ.
 */
class StampRenderer(ctx: Context) {
    private val oswaldMedium: Typeface = ResourcesCompat.getFont(ctx, R.font.oswald_medium) ?: Typeface.DEFAULT_BOLD
    private val oswaldRegular: Typeface = ResourcesCompat.getFont(ctx, R.font.oswald_regular) ?: Typeface.DEFAULT
    private val roboto: Typeface = ResourcesCompat.getFont(ctx, R.font.roboto_regular) ?: Typeface.DEFAULT
    private val robotoMedium: Typeface = ResourcesCompat.getFont(ctx, R.font.roboto_medium) ?: Typeface.DEFAULT_BOLD
    private val app = ctx.applicationContext
    private val fontCache = HashMap<String, Typeface>()

    companion object {
        /** 10 họ font số cho phần giờ (file res/font/t_<họ>_<b|m|l>.ttf, chỉ chứa chữ số). */
        val FONTS = listOf(
            "barlow" to "Barlow Condensed", "oswald" to "Oswald", "saira" to "Saira Extra Condensed",
            "antonio" to "Antonio", "teko" to "Teko", "robotoc" to "Roboto Condensed",
            "bigsh" to "Big Shoulders", "firac" to "Fira Sans Condensed", "sofiax" to "Sofia Sans Condensed",
            "encodec" to "Encode Sans Condensed"
        )
        val WEIGHTS = listOf("b" to "Đậm", "m" to "Vừa", "l" to "Mảnh")

        /** Chuẩn hóa: "barlow" (bản cũ) → "barlow:m". */
        fun norm(key: String): Pair<String, String> {
            val p = key.split(':')
            val fam = p.getOrNull(0)?.takeIf { f -> FONTS.any { it.first == f } } ?: "barlow"
            val w = p.getOrNull(1)?.takeIf { x -> WEIGHTS.any { it.first == x } } ?: "m"
            return fam to w
        }
        fun label(key: String): String {
            val (f, w) = norm(key)
            return (FONTS.first { it.first == f }.second) + " · " + WEIGHTS.first { it.first == w }.second
        }
    }

    /** Typeface của font số giờ (nạp 1 lần rồi giữ lại). */
    fun timeTypeface(key: String): Typeface {
        val (f, w) = norm(key)
        return fontCache.getOrPut("$f:$w") {
            val id = app.resources.getIdentifier("t_${f}_$w", "font", app.packageName)
            (if (id != 0) try { ResourcesCompat.getFont(app, id) } catch (_: Exception) { null } else null) ?: oswaldRegular
        }
    }
    private val box = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = Rect()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = 0xFF1A1A1A.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val YELLOW = 0xFFF2B134.toInt()

    /** [baseOverride] > 0: dùng làm cạnh chuẩn (cho hình mẫu nhỏ trong bảng Mẫu). */
    fun draw(c: Canvas, w: Int, h: Int, d: StampData, baseOverride: Float = 0f) {
        val base = if (baseOverride > 0f) baseOverride else min(w, h).toFloat()
        val u = base / 1080f * 100f
        val m = base * 0.04f
        var bottom = h - base * 0.043f - 0.1f * u
        text.color = d.color
        text.setShadowLayer(u * 0.06f, 0f, u * 0.02f, 0x8C000000.toInt())
        if (d.note.isNotBlank()) bottom = drawNote(c, w, d, u, m, bottom)
        val top = if (d.template == "checkin") drawCheckin(c, w, d, u, m, bottom) else drawTimeLoc(c, w, d, u, m, bottom)
        if (d.art.isNotBlank()) drawArt(c, w, d.art, u, m, top - 0.22f * u)
    }

    // ---------- Mẫu 1: Thời gian & Vị trí ----------
    private fun drawTimeLoc(c: Canvas, w: Int, d: StampData, u: Float, m: Float, bottom: Float): Float {
        var y = bottom
        text.typeface = roboto; text.textSize = 0.38f * u
        val lh = 0.38f * u * 1.3f
        val lines = ArrayList<String>()
        for (e in d.extras) lines += wrap(e, w - m * 2)
        if (d.addr.isNotBlank()) lines += wrap(d.addr, w - m * 2)
        for (i in lines.indices.reversed()) { c.drawText(lines[i], m, y, text); y -= lh }
        y -= if (lines.isEmpty()) 0.1f * u else 0.2f * u

        // Số giờ: font chọn trong Sửa Nhanh. Cỡ chữ tự canh để chữ số luôn cao bằng nhau dù đổi font.
        text.typeface = timeTypeface(d.timeFont)
        text.textSize = 100f
        text.getTextBounds("0", 0, 1, bounds)
        val digitH = (-bounds.top).coerceAtLeast(1).toFloat()
        text.textSize = 0.98f * u * 100f / digitH
        val tw = text.measureText(d.time)
        c.drawText(d.time, m, y, text)
        text.getTextBounds("0", 0, 1, bounds)
        val top = y + bounds.top
        val bx = m + tw + 0.28f * u
        fill.color = YELLOW
        c.drawRect(bx, top, bx + 0.07f * u, y, fill)
        text.typeface = oswaldRegular; text.textSize = 0.4f * u
        c.drawText(d.date, bx + 0.28f * u, top + 0.34f * u, text)
        c.drawText(d.dow, bx + 0.28f * u, y, text)
        return top
    }

    // ---------- Mẫu 2: Vào ca ----------
    private fun drawCheckin(c: Canvas, w: Int, d: StampData, u: Float, m: Float, bottom: Float): Float {
        val fs = 0.42f * u
        val lh = fs * 1.38f
        text.typeface = roboto; text.textSize = fs
        val tx = m + 0.32f * u
        val lines = ArrayList<String>()
        lines += d.dateNum
        for (e in d.extras) lines += wrap(e, w - tx - m)
        if (d.addr.isNotBlank()) lines += wrap(d.addr, w - tx - m)
        var y = bottom
        for (i in lines.indices.reversed()) { c.drawText(lines[i], tx, y, text); if (i > 0) y -= lh }
        val barTop = y - fs * 0.85f
        fill.color = YELLOW
        c.drawRect(m, barTop, m + 0.07f * u, bottom + fs * 0.2f, fill)

        // Nhãn: ô vàng "Điểm danh" + ô trắng giờ
        val bh = 0.82f * u
        val bBottom = barTop - 0.3f * u
        val bTop = bBottom - bh
        val r = 0.1f * u
        text.typeface = robotoMedium; text.textSize = 0.46f * u
        val labelW = text.measureText(d.badge) + 0.5f * u
        text.typeface = oswaldMedium; text.textSize = 0.66f * u
        val timeW = text.measureText(d.time) + 0.4f * u
        fill.setShadowLayer(u * 0.06f, 0f, u * 0.02f, 0x66000000)
        fill.color = Color.WHITE
        c.drawRoundRect(RectF(m, bTop, m + labelW + timeW, bBottom), r, r, fill)
        fill.clearShadowLayer()
        fill.color = 0xFFFFD54A.toInt()
        c.drawRoundRect(RectF(m, bTop, m + labelW, bBottom), r, r, fill)
        c.drawRect(m + labelW - r, bTop, m + labelW, bBottom, fill)

        val saveShadow = text.color
        text.clearShadowLayer()
        text.color = 0xFF1A1A1A.toInt()
        text.typeface = robotoMedium; text.textSize = 0.46f * u
        c.drawText(d.badge, m + 0.25f * u, bBottom - bh / 2 + 0.17f * u, text)
        text.color = 0xFF16233F.toInt()
        text.typeface = oswaldMedium; text.textSize = 0.66f * u
        c.drawText(d.time, m + labelW + 0.2f * u, bBottom - bh / 2 + 0.25f * u, text)
        text.color = saveShadow
        text.setShadowLayer(u * 0.06f, 0f, u * 0.02f, 0x8C000000.toInt())
        return bTop
    }

    // ---------- Ghi chú: dòng dưới cùng, khung nền mờ chuyển màu ----------
    private fun drawNote(c: Canvas, w: Int, d: StampData, u: Float, m: Float, bottom: Float): Float {
        val fs = 0.44f * u
        text.typeface = roboto; text.textSize = fs
        val padX = 0.32f * u
        val lines = wrap(d.note, w - m * 2 - padX * 2)
        val lh = fs * 1.32f
        val boxH = lh * lines.size + fs * 0.75f
        val textW = lines.maxOf { text.measureText(it) }
        val boxW = minOf(w - m * 2, maxOf(textW + padX * 2, w * 0.72f))
        val top = bottom + fs * 0.35f - boxH
        box.shader = LinearGradient(m, 0f, m + boxW, 0f,
            intArrayOf(0x8C4A4A4A.toInt(), 0x5C4A4A4A, 0x264A4A4A), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        val r = 0.14f * u
        c.drawRoundRect(RectF(m - 0.06f * u, top, m - 0.06f * u + boxW, top + boxH), r, r, box)
        var y = top + fs * 0.38f + fs * 0.95f
        for (l in lines) { c.drawText(l, m + padX - 0.06f * u, y, text); y += lh }
        return top - 0.3f * u
    }

    // ---------- Kiểu chữ nghệ thuật: chữ vàng to, viền tối ----------
    private fun drawArt(c: Canvas, w: Int, art: String, u: Float, m: Float, bottomY: Float) {
        text.typeface = oswaldMedium; text.textSize = 0.62f * u
        stroke.typeface = oswaldMedium; stroke.textSize = 0.62f * u; stroke.strokeWidth = 0.09f * u
        val lines = wrap(art, w - m * 2)
        var y = bottomY
        val saved = text.color
        text.color = 0xFFFFD54A.toInt()
        for (i in lines.indices.reversed()) {
            c.drawText(lines[i], m, y, stroke)
            c.drawText(lines[i], m, y, text)
            y -= 0.62f * u * 1.15f
        }
        text.color = saved
    }

    private fun wrap(s: String, maxW: Float): List<String> {
        val out = ArrayList<String>()
        for (par in s.split('\n')) {
            var line = ""
            for (word in par.split(' ')) {
                val t = if (line.isEmpty()) word else "$line $word"
                if (text.measureText(t) > max(10f, maxW) && line.isNotEmpty()) { out.add(line); line = word } else line = t
            }
            if (line.isNotEmpty()) out.add(line)
        }
        return out
    }
}

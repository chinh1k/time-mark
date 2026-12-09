package com.chinh.cameragio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Lớp phủ dấu giờ trên khung ngắm, tự cập nhật mỗi giây. */
class StampView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var renderer: StampRenderer? = null
    var dataProvider: (() -> StampData)? = null
    /** Chỉ dùng ở chế độ video: đẩy dòng chữ lên trên thanh công cụ trong suốt cho dễ đọc. */
    var bottomInset = 0
        set(x) { if (field != x) { field = x; invalidate() } }
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { invalidate(); h.postDelayed(this, 1000) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick) }
    override fun onDetachedFromWindow() { h.removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val r = renderer ?: return
        val d = dataProvider?.invoke() ?: return
        r.draw(canvas, width, height - bottomInset, d)
    }
}

/** Đường lưới 3x3. */
class GridOverlay @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x8CFFFFFF.toInt(); strokeWidth = resources.displayMetrics.density
    }
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        for (i in 1..2) {
            canvas.drawLine(w * i / 3, 0f, w * i / 3, h, p)
            canvas.drawLine(0f, h * i / 3, w, h * i / 3, p)
        }
    }
}

/** Nút chụp: vòng đen; chế độ video có lõi đỏ, khi đang quay lõi thành ô vuông. */
class ShutterView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var videoMode = false
        set(v) { field = v; invalidate() }
    var recording = false
        set(v) { field = v; invalidate() }
    /** Chế độ video: vòng trắng, lõi trong suốt, hợp với thanh công cụ trong suốt. */
    var light = false
        set(v) { field = v; ring.color = if (v) Color.WHITE else 0xFF111111.toInt(); invalidate() }
    private val d = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF111111.toInt(); strokeWidth = 7 * d }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0262B.toInt() }

    init { isClickable = true; isFocusable = true }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        animate().scaleX(if (pressed) 0.92f else 1f).scaleY(if (pressed) 0.92f else 1f).setDuration(80).start()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = min(width, height) / 2f - ring.strokeWidth / 2
        if (!light) canvas.drawCircle(cx, cy, r, fill)
        canvas.drawCircle(cx, cy, r, ring)
        if (videoMode) {
            if (recording) {
                val s = r * 0.42f
                canvas.drawRoundRect(RectF(cx - s, cy - s, cx + s, cy + s), 6 * d, 6 * d, red)
            } else canvas.drawCircle(cx, cy, r * 0.72f, red)
        }
    }
}

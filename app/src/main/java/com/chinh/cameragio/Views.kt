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
    /** Phần mép dưới khung bị thanh công cụ che (luôn tính, kể cả khi thanh trong suốt) – dùng khi chữ xoay ngang. */
    var visibleInset = 0
        set(x) { if (field != x) { field = x; invalidate() } }
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { invalidate(); h.postDelayed(this, 1000) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick) }
    override fun onDetachedFromWindow() { h.removeCallbacks(tick); super.onDetachedFromWindow() }

    // ---- Xoay theo hướng cầm máy ----
    private var angle = 0f            // góc đang vẽ (độ, chiều kim đồng hồ)
    private var anim: android.animation.ValueAnimator? = null

    /** Đặt hướng chữ: 0 = dọc, 90 = xoay ngang (đỉnh máy sang phải), 180 = ngược, 270 = ngang (đỉnh máy sang trái). */
    fun setOrientationDeg(target: Int, animate: Boolean = true) {
        val cur = angle
        var delta = ((target - cur) % 360f + 540f) % 360f - 180f   // quay đường ngắn nhất
        if (kotlin.math.abs(delta) < 0.5f) return
        anim?.cancel()
        if (!animate) { angle = (cur + delta + 360f) % 360f; invalidate(); return }
        anim = android.animation.ValueAnimator.ofFloat(cur, cur + delta).apply {
            duration = 260
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { angle = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { angle = ((angle % 360f) + 360f) % 360f }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val r = renderer ?: return
        val d = dataProvider?.invoke() ?: return
        val a = ((angle % 360f) + 360f) % 360f
        if (a < 0.5f || a > 359.5f) { r.draw(canvas, width, height - bottomInset, d); return }
        // Khi xoay: chỉ vẽ trong phần khung KHÔNG bị thanh công cụ che, để chữ không bị cắt
        val w = width.toFloat(); val hh = (height - visibleInset).toFloat()
        if (w <= 0f || hh <= 0f) return
        // Khung ảo xoay quanh tâm: dọc ↔ ngang, chuyển dần trong lúc xoay
        val rad = Math.toRadians(a.toDouble())
        val s2 = (Math.sin(rad) * Math.sin(rad)).toFloat()
        val vw = w * (1 - s2) + hh * s2
        val vh = hh * (1 - s2) + w * s2
        canvas.save()
        canvas.translate(w / 2f, hh / 2f)
        canvas.rotate(a)
        canvas.translate(-vw / 2f, -vh / 2f)
        r.draw(canvas, vw.toInt(), vh.toInt(), d, kotlin.math.min(w, hh))
        canvas.restore()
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

/** Một lựa chọn trong menu xổ xuống. */
data class MenuOpt(val id: String, val label: String, val icon: Int)

/** Menu xổ xuống ngay dưới nút (dùng cho Tỉ lệ và Flash). */
object DropMenu {
    fun show(anchor: View, opts: List<MenuOpt>, current: String, onPick: (String) -> Unit) {
        val ctx = anchor.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val box = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(14).toFloat() }
        }
        val pw = android.widget.PopupWindow(box, dp(210), android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true)
        for (o in opts) {
            val sel = o.id == current
            val row = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                minimumHeight = dp(50)
                setPadding(dp(16), dp(4), dp(14), dp(4))
                if (sel) setBackgroundColor(0xFFEFF4FF.toInt())
                setOnClickListener { pw.dismiss(); onPick(o.id) }
            }
            row.addView(android.widget.ImageView(ctx).apply {
                setImageResource(o.icon)
                if (sel) setColorFilter(0xFF2F6BEB.toInt())
            }, android.widget.LinearLayout.LayoutParams(dp(24), dp(24)))
            row.addView(android.widget.TextView(ctx).apply {
                text = o.label; textSize = 16f
                setTextColor(if (sel) 0xFF2F6BEB.toInt() else 0xFF222222.toInt())
                if (sel) typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(dp(14), 0, 0, 0)
            }, android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (sel) row.addView(android.widget.ImageView(ctx).apply { setImageResource(R.drawable.ic_check) },
                android.widget.LinearLayout.LayoutParams(dp(22), dp(22)))
            box.addView(row)
        }
        pw.elevation = dp(10).toFloat()
        pw.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        pw.isOutsideTouchable = true
        // Canh mép phải menu thẳng mép phải nút
        pw.showAsDropDown(anchor, anchor.width - dp(210), dp(2))
    }
}

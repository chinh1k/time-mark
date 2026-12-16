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
    /** Phần mép dưới khung bị thanh trắng che: đẩy chữ lên cho khỏi bị che (thanh trong suốt thì = 0). */
    var bottomInset = 0
        set(x) { if (field != x) { field = x; invalidate() } }
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { invalidate(); h.postDelayed(this, 1000) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick) }
    override fun onDetachedFromWindow() { h.removeCallbacks(tick); anim?.cancel(); prog = 1f; super.onDetachedFromWindow() }

    // ---- Xoay theo hướng cầm máy ----
    // Chữ luôn bám vào góc "dưới-trái" của ảnh theo hướng đang cầm máy:
    //   0° (dọc)                  → góc dưới-trái màn hình
    //   90° (đỉnh máy sang trái)  → góc trên-trái
    //   180° (cầm ngược)          → góc trên-phải
    //   270° (đỉnh máy sang phải) → góc dưới-phải
    // Đổi hướng:
    //   - 2 góc cùng mép dưới (hoặc cùng mép trên): chữ trượt thẳng theo mép đó, vừa trượt vừa xoay.
    //   - Còn lại (đi dọc cạnh dài / chéo màn hình): chữ mờ dần tại góc cũ, hiện dần tại góc mới,
    //     không bao giờ đi qua giữa màn hình.
    private var deg = 0                      // hướng đích (0/90/180/270)
    private var startAngle = 0f
    private var endAngle = 0f
    private var sAx = 0f; private var sAy = 0f; private var sVw = 0f; private var sVh = 0f
    private var prog = 1f                    // 0 → 1 trong lúc chuyển
    private var slide = true                 // true = trượt, false = mờ cũ / hiện mới
    private var anim: android.animation.ValueAnimator? = null

    /** Điểm neo (x, y) và kích thước khung ảo (rộng, cao) của chữ ở hướng [d]. */
    private fun corner(d: Int, w: Float, hh: Float): FloatArray = when (((d % 360) + 360) % 360) {
        90 -> floatArrayOf(0f, 0f, hh, w)
        180 -> floatArrayOf(w, 0f, w, hh)
        270 -> floatArrayOf(w, hh, hh, w)
        else -> floatArrayOf(0f, hh, w, hh)
    }

    /** Trạng thái chính đang hiện: neo x, neo y, khung ảo rộng, cao, góc xoay. */
    private fun state(w: Float, hh: Float): FloatArray {
        val e = corner(deg, w, hh)
        val p = prog
        if (p >= 1f || (!slide && p >= 0.5f)) return floatArrayOf(e[0], e[1], e[2], e[3], endAngle)
        if (!slide) return floatArrayOf(sAx, sAy, sVw, sVh, startAngle)
        fun l(a: Float, b: Float) = a + (b - a) * p
        return floatArrayOf(l(sAx, e[0]), l(sAy, e[1]), l(sVw, e[2]), l(sVh, e[3]), l(startAngle, endAngle))
    }

    /** Đặt hướng chữ: 0 = dọc, 90 = xoay ngang (đỉnh máy sang trái), 180 = ngược, 270 = ngang (đỉnh máy sang phải). */
    fun setOrientationDeg(target: Int, animate: Boolean = true) {
        val t = ((target % 360) + 360) % 360
        if (t == deg) return
        val w = width.toFloat(); val hh = (height - bottomInset).toFloat()
        val cur = state(w, hh)                     // bắt đầu từ đúng chỗ đang hiện (kể cả khi đang chuyển dở)
        anim?.cancel(); anim = null
        val a0 = ((cur[4] % 360f) + 360f) % 360f
        val delta = ((t - a0) % 360f + 540f) % 360f - 180f   // xoay đường ngắn nhất
        sAx = cur[0]; sAy = cur[1]; sVw = cur[2]; sVh = cur[3]
        startAngle = a0; endAngle = a0 + delta
        deg = t
        val e = corner(t, w, hh)
        slide = kotlin.math.abs(e[1] - sAy) < 1f    // cùng mép dưới / cùng mép trên → trượt
        if (!animate || w <= 0f || hh <= 0f) { prog = 1f; invalidate(); return }
        prog = 0f
        anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (slide) 300 else 320
            interpolator = if (slide) android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
                           else android.view.animation.LinearInterpolator()
            addUpdateListener { prog = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /** Vẽ khối chữ với góc dưới-trái đặt tại (ax, ay), xoay [ang] độ quanh điểm đó. */
    private fun drawAt(canvas: Canvas, r: StampRenderer, d: StampData, ax: Float, ay: Float, vw: Float, vh: Float,
                       ang: Float, alpha: Float, sc: Float, base: Float) {
        if (alpha <= 0.01f) return
        val cnt = if (alpha < 0.99f) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (alpha * 255).toInt())
                  else canvas.save()
        canvas.translate(ax, ay)
        canvas.rotate(ang)
        if (sc != 1f) canvas.scale(sc, sc)
        canvas.translate(0f, -vh)
        r.draw(canvas, vw.toInt(), vh.toInt(), d, base)
        canvas.restoreToCount(cnt)
    }

    override fun onDraw(canvas: Canvas) {
        val r = renderer ?: return
        val d = dataProvider?.invoke() ?: return
        val w = width.toFloat(); val hh = (height - bottomInset).toFloat()
        if (w <= 0f || hh <= 0f) return
        val base = min(w, hh)
        val p = prog
        if (p >= 1f) {
            val a = ((endAngle % 360f) + 360f) % 360f
            if (a < 0.5f || a > 359.5f) { r.draw(canvas, width, height - bottomInset, d); return }
            val e = corner(deg, w, hh)
            drawAt(canvas, r, d, e[0], e[1], e[2], e[3], endAngle, 1f, 1f, base)
            return
        }
        if (slide) {
            val st = state(w, hh)
            drawAt(canvas, r, d, st[0], st[1], st[2], st[3], st[4], 1f - 0.4f * Math.sin(Math.PI * p).toFloat(), 1f, base)
        } else {
            // Góc cũ mờ dần (thu nhỏ nhẹ về góc), góc mới hiện dần (phóng nhẹ từ góc ra)
            val out = 1f - smooth(0f, 0.55f, p)
            drawAt(canvas, r, d, sAx, sAy, sVw, sVh, startAngle, out, 1f - 0.08f * (1f - out), base)
            val inn = smooth(0.3f, 1f, p)
            val e = corner(deg, w, hh)
            drawAt(canvas, r, d, e[0], e[1], e[2], e[3], endAngle, inn, 0.92f + 0.08f * inn, base)
        }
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

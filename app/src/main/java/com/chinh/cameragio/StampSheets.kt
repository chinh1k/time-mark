package com.chinh.cameragio

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat

/** Khung chung cho bảng trượt từ dưới lên. */
private abstract class BottomSheet(protected val act: Activity) {
    protected val d = act.resources.displayMetrics.density
    protected fun dp(v: Int) = (v * d).toInt()
    protected lateinit var dlg: Dialog

    protected fun round(color: Int, r: Int, topOnly: Boolean = false) = GradientDrawable().apply {
        setColor(color)
        val rr = dp(r).toFloat()
        cornerRadii = if (topOnly) floatArrayOf(rr, rr, rr, rr, 0f, 0f, 0f, 0f) else floatArrayOf(rr, rr, rr, rr, rr, rr, rr, rr)
    }

    protected fun open(content: View) {
        dlg = Dialog(act)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.setContentView(content)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.45f)
        }
        dlg.show()
    }

    protected fun header(title: String, leftIcon: Int?, onLeft: (() -> Unit)?, centered: Boolean): View {
        val h = FrameLayout(act).apply { setPadding(dp(14), dp(10), dp(10), dp(10)); background = round(0xFFF7F7F8.toInt(), 18, true) }
        h.addView(TextView(act).apply {
            text = title; textSize = 20f; setTextColor(0xFF111111.toInt()); typeface = Typeface.DEFAULT_BOLD
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            if (centered) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL).apply { if (!centered) marginStart = dp(4) })
        if (leftIcon != null) h.addView(ImageButton(act).apply {
            setImageResource(leftIcon); setBackgroundColor(Color.TRANSPARENT); setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onLeft?.invoke() }
        }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START or Gravity.CENTER_VERTICAL))
        h.addView(ImageButton(act).apply {
            setImageResource(R.drawable.ic_close); setBackgroundColor(Color.TRANSPARENT); setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { dlg.dismiss() }
        }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END or Gravity.CENTER_VERTICAL))
        return h
    }

    protected fun divider() = View(act).apply { setBackgroundColor(0xFFEDEDED.toInt()) }
}

/**
 * "Sửa Nhanh": bật/tắt và sửa các dòng trên dấu giờ (Công ty, Họ tên, Kiểu chữ nghệ thuật, Ghi chú, Tùy chỉnh),
 * đổi màu chữ, mở bảng Mẫu.
 */
class QuickEditSheet(
    activity: Activity,
    private val s: Settings,
    private val renderer: StampRenderer,
    private val onChange: () -> Unit,
    private val openTemplates: () -> Unit
) {
    private val sheet = object : BottomSheet(activity) {
        lateinit var list: LinearLayout

        fun show() {
            val root = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; background = round(Color.WHITE, 18, true) }
            root.addView(header("Sửa Nhanh", null, null, false))
            root.addView(divider(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            val scroll = ScrollView(act)
            list = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(list)
            val maxH = (act.resources.displayMetrics.heightPixels * 0.5f).toInt()
            root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            scroll.viewTreeObserver.addOnGlobalLayoutListener {
                if (scroll.height > maxH) scroll.layoutParams = scroll.layoutParams.apply { height = maxH }
            }
            render()

            // "Chỉnh sửa tất cả? Chỉnh sửa mẫu >"
            val link = LinearLayout(act).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18)) }
            link.addView(TextView(act).apply { text = "Chỉnh sửa tất cả? "; textSize = 16f; setTextColor(0xFF999999.toInt()) })
            link.addView(TextView(act).apply {
                text = "Chỉnh sửa mẫu ›"; textSize = 16f; setTextColor(0xFF2F6BEB.toInt())
                setOnClickListener { dlg.dismiss(); openTemplates() }
            })
            root.addView(link)

            val bar = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(12), dp(16), dp(16)); setBackgroundColor(0xFFF7F7F8.toInt())
            }
            bar.addView(TextView(act).apply {
                text = "Màu"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(0xFF333333.toInt())
                background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(10).toFloat(); setStroke(dp(1), 0xFFCCCCCC.toInt()) }
                setOnClickListener { pickColor() }
            }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(12) })
            bar.addView(TextView(act).apply {
                text = "Xong"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
                background = round(0xFF2F6BEB.toInt(), 10)
                setOnClickListener { dlg.dismiss() }
            }, LinearLayout.LayoutParams(0, dp(50), 2.6f))
            root.addView(bar)
            open(root)
        }

        fun render() {
            list.removeAllViews()
            if (s.template == "checkin") {
                addRow(null, "Nhãn: ${s.badge}", true) { editText("Nhãn chấm công", s.badge) { v -> s.badge = v.ifBlank { "Điểm danh" } } }
            }
            addRow(null, "Font giờ: " + StampRenderer.label(s.timeFont), true) { pickFont() }
            for ((k, label) in listOf("company" to "Công ty", "name" to "Họ tên", "art" to "Kiểu chữ nghệ thuật", "note" to "Ghi chú")) {
                val v = s.fieldText(k)
                val shown = if (v.isBlank()) label else "$label: $v"
                addRow(k, shown, v.isNotBlank()) {
                    editText(label, v) { nv -> s.setFieldText(k, nv); if (nv.isNotBlank()) s.setFieldOn(k, true) }
                }
            }
            s.customFields.forEachIndexed { i, f ->
                addCustomRow(i, f)
            }
            // + Tùy chỉnh
            val add = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(64)
                setPadding(dp(20), dp(8), dp(16), dp(8))
                setOnClickListener { editCustom(-1, null) }
            }
            add.addView(TextView(act).apply {
                text = "+"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(0xFF2F6BEB.toInt())
                background = round(0xFFEAF1FE.toInt(), 6)
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
            add.addView(TextView(act).apply {
                text = "Tùy chỉnh"; textSize = 18f; setTextColor(0xFF2F6BEB.toInt()); typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(18), 0, 0, 0)
            })
            list.addView(add)
        }

        private fun rowBase(): LinearLayout = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(64)
            setPadding(dp(14), dp(6), dp(12), dp(6))
        }

        private fun addRow(key: String?, label: String, hasValue: Boolean, onEdit: () -> Unit) {
            val row = rowBase()
            if (key != null) {
                val sw = SwitchCompat(act).apply { isChecked = s.fieldOn(key) }
                sw.setOnCheckedChangeListener { _, c ->
                    if (c && s.fieldText(key).isBlank()) { sw.isChecked = false; onEdit(); return@setOnCheckedChangeListener }
                    s.setFieldOn(key, c); onChange()
                }
                row.addView(sw, LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT))
            } else row.addView(View(act), LinearLayout.LayoutParams(dp(60), 1))
            row.addView(TextView(act).apply {
                text = label; textSize = 18f; maxLines = 2
                setTextColor(if (hasValue && (key == null || s.fieldOn(key))) 0xFF222222.toInt() else 0xFF999999.toInt())
                setPadding(dp(14), 0, dp(8), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(ImageView(act).apply { setImageResource(R.drawable.ic_chevron) }, LinearLayout.LayoutParams(dp(26), dp(26)))
            row.setOnClickListener { onEdit() }
            list.addView(row)
            list.addView(divider(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(88) })
        }

        private fun addCustomRow(i: Int, f: CustomField) {
            val row = rowBase()
            val sw = SwitchCompat(act).apply { isChecked = f.on }
            sw.setOnCheckedChangeListener { _, c ->
                s.customFields = s.customFields.toMutableList().also { it[i] = it[i].copy(on = c) }; onChange()
            }
            row.addView(sw, LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(TextView(act).apply {
                text = if (f.label.isBlank()) f.value else "${f.label}: ${f.value}"; textSize = 18f; maxLines = 2
                setTextColor(if (f.on) 0xFF222222.toInt() else 0xFF999999.toInt()); setPadding(dp(14), 0, dp(8), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(ImageView(act).apply { setImageResource(R.drawable.ic_chevron) }, LinearLayout.LayoutParams(dp(26), dp(26)))
            row.setOnClickListener { editCustom(i, f) }
            list.addView(row)
            list.addView(divider(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(88) })
        }

        /** Bảng chọn font giờ: 3 độ đậm ở trên, 10 font bên dưới (mỗi dòng xem trước "01:44"). */
        private fun pickFont() {
            var (fam, wt) = StampRenderer.norm(s.timeFont)
            val root = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), 0) }
            val seg = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; background = round(0xFFEEEEEE.toInt(), 10); setPadding(dp(3), dp(3), dp(3), dp(3)) }
            root.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val list = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
            val scroll = ScrollView(act).apply { addView(list) }
            root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (act.resources.displayMetrics.heightPixels * 0.55f).toInt()))
            lateinit var dialog: AlertDialog
            lateinit var draw: () -> Unit
            draw = {
                seg.removeAllViews()
                for ((w, wl) in StampRenderer.WEIGHTS) {
                    val on = w == wt
                    seg.addView(TextView(act).apply {
                        text = wl; textSize = 16f; gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
                        setTextColor(if (on) 0xFF111111.toInt() else 0xFF666666.toInt())
                        if (on) { background = round(Color.WHITE, 8); typeface = Typeface.DEFAULT_BOLD }
                        setOnClickListener { wt = w; draw() }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
                list.removeAllViews()
                for ((f, fl) in StampRenderer.FONTS) {
                    val on = f == fam
                    val row = LinearLayout(act).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(4), dp(14), dp(4))
                        background = round(if (on) 0xFFEAF1FE.toInt() else Color.WHITE, 10)
                        setOnClickListener {
                            fam = f; s.timeFont = "$f:$wt"; onChange(); render(); dialog.dismiss()
                        }
                    }
                    row.addView(TextView(act).apply {
                        text = "01:44"; textSize = 38f; setTextColor(0xFF111111.toInt())
                        typeface = renderer.timeTypeface("$f:$wt"); includeFontPadding = false
                    }, LinearLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT))
                    row.addView(TextView(act).apply {
                        text = fl; textSize = 15f; setTextColor(if (on) 0xFF2F6BEB.toInt() else 0xFF444444.toInt())
                        if (on) typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(10), 0, 0, 0)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(4) })
                }
            }
            draw()
            dialog = AlertDialog.Builder(act).setTitle("Font số giờ").setView(root)
                .setPositiveButton("Dùng độ đậm này") { _, _ -> s.timeFont = "$fam:$wt"; onChange(); render() }
                .setNegativeButton("Đóng", null).create()
            dialog.show()
        }

        private fun editText(title: String, cur: String, save: (String) -> Unit) {
            val input = EditText(act).apply {
                setText(cur); setSelection(cur.length); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            val box = FrameLayout(act).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
            AlertDialog.Builder(act).setTitle(title).setView(box)
                .setPositiveButton("Lưu") { _, _ -> save(input.text.toString().trim()); onChange(); render() }
                .setNegativeButton("Hủy", null).show()
        }

        private fun editCustom(i: Int, f: CustomField?) {
            val box = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
            val l = EditText(act).apply { hint = "Tên dòng (VD: Mã NV, Phòng)"; setText(f?.label ?: "") }
            val v = EditText(act).apply { hint = "Nội dung"; setText(f?.value ?: "") }
            box.addView(l); box.addView(v)
            val b = AlertDialog.Builder(act).setTitle(if (f == null) "Thêm dòng tùy chỉnh" else "Sửa dòng").setView(box)
                .setPositiveButton("Lưu") { _, _ ->
                    val nf = CustomField(l.text.toString().trim(), v.text.toString().trim(), true)
                    if (nf.value.isNotEmpty() || nf.label.isNotEmpty()) {
                        val cur = s.customFields.toMutableList()
                        if (i >= 0) cur[i] = nf else cur += nf
                        s.customFields = cur; onChange(); render()
                    }
                }
                .setNegativeButton("Hủy", null)
            if (i >= 0) b.setNeutralButton("Xóa") { _, _ ->
                s.customFields = s.customFields.toMutableList().also { it.removeAt(i) }; onChange(); render()
            }
            b.show()
        }

        private fun pickColor() {
            val colors = listOf(Color.WHITE, 0xFFFFD54A.toInt(), 0xFFFF5252.toInt(), 0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFF111111.toInt())
            val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(dp(12), dp(16), dp(12), dp(8)) }
            lateinit var dialog: AlertDialog
            for (col in colors) {
                row.addView(View(act).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL; setColor(col)
                        setStroke(dp(if (col == s.textColor) 4 else 1), if (col == s.textColor) 0xFF2F6BEB.toInt() else 0xFFBBBBBB.toInt())
                    }
                    setOnClickListener { s.textColor = col; onChange(); dialog.dismiss() }
                }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(6); marginEnd = dp(6) })
            }
            dialog = AlertDialog.Builder(act).setTitle("Màu chữ").setView(row).setNegativeButton("Đóng", null).create()
            dialog.show()
        }
    }

    fun show() = sheet.show()
}

/** Bảng "Mẫu": chọn 1 trong 2 mẫu; nút ⊘ để tắt dấu giờ. */
class TemplateSheet(
    activity: Activity,
    private val s: Settings,
    private val renderer: StampRenderer,
    private val sample: () -> StampData,
    private val onChange: () -> Unit
) {
    private val sheet = object : BottomSheet(activity) {
        fun show() {
            val root = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; background = round(Color.WHITE, 18, true) }
            root.addView(header("Mẫu", R.drawable.ic_block, {
                s.stamp = false; onChange(); dlg.dismiss()
            }, true))
            root.addView(divider(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            val grid = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(10), dp(16), dp(10), dp(28)) }
            for ((id, name) in listOf("time" to "Thời gian & Vị trí", "checkin" to "Vào ca")) {
                val sel = s.stamp && s.template == id
                val card = LinearLayout(act).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(6), dp(6), dp(6), dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat(); setColor(Color.WHITE)
                        if (sel) setStroke(dp(2), 0xFF2F6BEB.toInt())
                    }
                    setOnClickListener { s.template = id; s.stamp = true; onChange(); dlg.dismiss() }
                }
                val img = ImageView(act).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(thumb(id))
                    background = round(0xFF5E636B.toInt(), 8)
                    clipToOutline = true
                }
                card.addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
                card.addView(TextView(act).apply {
                    text = name; textSize = 16f; setTextColor(0xFF222222.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
                })
                grid.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
            }
            root.addView(grid)
            open(root)
        }

        private fun thumb(id: String): Bitmap {
            val w = 1080; val h = 660
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.drawColor(0xFF5E636B.toInt())
            val d = sample().copy(template = id, art = "", extras = emptyList())
            renderer.draw(c, w, h, d, 1080f)
            return b
        }
    }

    fun show() = sheet.show()
}

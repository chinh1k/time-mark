package com.chinh.cameragio

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Trang "Cài đặt camera" toàn màn hình.
 * Thay đổi chỉ áp dụng khi bấm "Lưu" (góc trên bên phải); lưu xong tự quay về màn hình chụp.
 * [supportedModes]: các chế độ chụp đặc biệt máy hỗ trợ (hdr, night, auto).
 * [onSaved]: gọi với danh sách cài đặt đã đổi.
 * [info]: thông số camera đang thật sự dùng (độ phân giải, bitrate...), hiện ở đầu trang.
 */
class SettingsDialog(
    private val ctx: Context,
    private val s: Settings,
    private val supportedModes: List<String>,
    private val info: String = "",
    private val onSaved: (Set<String>) -> Unit
) {
    // Bản nháp: chỉ ghi vào Settings khi bấm Lưu
    private val draft = HashMap<String, String>()
    private val draftBool = HashMap<String, Boolean>()
    private fun getV(k: String) = draft[k] ?: s.get(k)
    private fun getB(k: String) = draftBool[k] ?: s.getBool(k)

    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private lateinit var body: LinearLayout

    private sealed class Row {
        class Group(val title: String) : Row()
        class Seg(val key: String, val label: String, val opts: List<Pair<String, String>>) : Row()
        class Sw(val key: String, val label: String, val hint: String = "") : Row()
    }

    private fun rows(): List<Row> {
        val modes = mutableListOf("normal" to "Thường")
        if ("auto" in supportedModes) modes += "auto" to "Tự động"
        if ("hdr" in supportedModes) modes += "hdr" to "HDR"
        if ("night" in supportedModes) modes += "night" to "Đêm"
        val r = mutableListOf<Row>(
            Row.Group("Ảnh"),
            Row.Seg("photoRes", "Độ phân giải ảnh", listOf("max" to "Cao nhất", "12" to "12MP", "8" to "8MP")),
            Row.Seg("ratio", "Tỉ lệ khung ảnh", listOf("3:4" to "3:4", "9:16" to "9:16", "1:1" to "1:1", "full" to "Full")),
        )
        if (modes.size > 1) r += Row.Seg("captureMode", "Chế độ chụp", modes)
        r += listOf(
            Row.Sw("hq", "Ưu tiên chất lượng", "Chụp chậm hơn một chút, ảnh nét hơn, lưu JPEG chất lượng 100%"),
            Row.Group("Video"),
            Row.Seg("vidRes", "Độ phân giải video", listOf("hd" to "720p", "fhd" to "1080p", "uhd" to "4K")),
            Row.Seg("vRatio", "Tỉ lệ khung video", listOf("3:4" to "3:4", "9:16" to "9:16", "1:1" to "1:1", "full" to "Full")),
            Row.Seg("fps", "Tốc độ khung hình", listOf("30" to "30 fps", "60" to "60 fps")),
            Row.Seg("vBitrate", "Bitrate video", listOf("high" to "Cao nhất", "std" to "Thường")),
            Row.Sw("stab", "Chống rung video", "Nếu máy hỗ trợ"),
            Row.Group("Chung"),
            Row.Seg("flash", "Flash", listOf("off" to "Tắt", "auto" to "Tự động", "on" to "Bật", "torch" to "Sáng")),
            Row.Seg("timer", "Hẹn giờ chụp", listOf("0" to "Tắt", "3" to "3s", "5" to "5s", "10" to "10s")),
            Row.Sw("grid", "Đường lưới", "Chia khung 3×3 để căn bố cục"),
            Row.Sw("sound", "Âm thanh chụp"),
            Row.Sw("mirror", "Lật ảnh camera trước", "Lưu giống như khi nhìn gương"),
            Row.Sw("volumeKey", "Nút âm lượng để chụp"),
            Row.Group("Dấu thời gian"),
            Row.Sw("stamp", "Đóng dấu ngày giờ", "In giờ, ngày, thứ lên ảnh và video"),
            Row.Sw("showAddr", "Hiện địa chỉ GPS"),
            Row.Group("Riêng tư"),
            Row.Sw("gpsInFile", "Ghi tọa độ GPS vào file", "Tắt để ảnh/video gửi đi không lộ vị trí chính xác. Dòng địa chỉ in trên ảnh vẫn giữ nguyên."),
        )
        return r
    }

    fun show() {
        val dlg = Dialog(ctx, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF4F4F5.toInt()) }

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE); setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        head.addView(ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_back); setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { dlg.dismiss() }
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        head.addView(TextView(ctx).apply {
            text = "Cài đặt camera"; textSize = 19f; setTextColor(0xFF111111.toInt()); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(ctx).apply {
            text = "Lưu"; textSize = 17f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = round(0xFF2F6BEB.toInt(), 10)
            setPadding(dp(20), dp(8), dp(20), dp(8))
            setOnClickListener { save(dlg) }
        })
        root.addView(head)

        val scroll = ScrollView(ctx)
        body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(4), dp(14), dp(30)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        render()

        dlg.setContentView(root)
        dlg.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            statusBarColor = Color.WHITE
            WindowCompat.setDecorFitsSystemWindows(this, false)
            WindowCompat.getInsetsController(this, decorView).isAppearanceLightStatusBars = true
        }
        // Chừa chỗ cho thanh thông báo / thanh điều hướng (không để tiêu đề đè lên giờ)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            ins
        }
        dlg.show()
    }

    private fun save(dlg: Dialog) {
        val changed = HashSet<String>()
        for ((k, v) in draft) if (s.get(k) != v) { s.set(k, v); changed += k }
        for ((k, v) in draftBool) if (s.getBool(k) != v) { s.setBool(k, v); changed += k }
        dlg.dismiss()
        onSaved(changed)
    }

    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun render() {
        body.removeAllViews()
        if (info.isNotEmpty()) {
            body.addView(TextView(ctx).apply {
                text = "Đang dùng"; textSize = 13f; setTextColor(0xFF777777.toInt())
                setPadding(dp(6), dp(16), dp(6), dp(6))
            })
            body.addView(TextView(ctx).apply {
                text = info; textSize = 14f; setTextColor(0xFF333333.toInt()); setLineSpacing(dp(3).toFloat(), 1f)
                background = round(Color.WHITE, 14); setPadding(dp(16), dp(12), dp(16), dp(12))
            })
        }
        var card: LinearLayout? = null
        for (row in rows()) {
            when (row) {
                is Row.Group -> {
                    body.addView(TextView(ctx).apply {
                        text = row.title; textSize = 13f; setTextColor(0xFF777777.toInt())
                        setPadding(dp(6), dp(16), dp(6), dp(6))
                    })
                    card = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; background = round(Color.WHITE, 14) }
                    body.addView(card)
                }
                is Row.Seg -> card?.addView(segRow(row))
                is Row.Sw -> card?.addView(swRow(row))
            }
        }
    }

    private fun label(title: String, hint: String): View {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(ctx).apply { text = title; textSize = 16f; setTextColor(0xFF111111.toInt()) })
        if (hint.isNotEmpty()) box.addView(TextView(ctx).apply { text = hint; textSize = 13f; setTextColor(0xFF888888.toInt()) })
        return box
    }

    private fun rowBox(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56); setPadding(dp(16), dp(10), dp(12), dp(10))
    }

    private fun segRow(row: Row.Seg): View {
        val box = rowBox()
        box.addView(label(row.label, ""), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val seg = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; background = round(0xFFEEEEEE.toInt(), 9); setPadding(dp(2), dp(2), dp(2), dp(2)) }
        val cur = getV(row.key)
        for ((v, t) in row.opts) {
            val on = v == cur
            seg.addView(TextView(ctx).apply {
                text = t; textSize = 14f; setPadding(dp(9), dp(6), dp(9), dp(6)); maxLines = 1
                setTextColor(if (on) 0xFF111111.toInt() else 0xFF555555.toInt())
                if (on) { background = round(Color.WHITE, 7); typeface = Typeface.DEFAULT_BOLD; elevation = d }
                setOnClickListener { if (!on) { draft[row.key] = v; render() } }
            })
        }
        box.addView(seg)
        return box
    }

    private fun swRow(row: Row.Sw): View {
        val box = rowBox()
        box.addView(label(row.label, row.hint), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = SwitchCompat(ctx).apply { isChecked = getB(row.key) }
        sw.setOnCheckedChangeListener { _, c -> draftBool[row.key] = c }
        box.addView(sw)
        box.setOnClickListener { sw.toggle() }
        return box
    }
}

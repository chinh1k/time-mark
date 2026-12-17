package com.chinh.cameragio

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.location.Location
import android.media.MediaActionSound
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Rational
import android.util.Size
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.effects.Frame
import androidx.camera.effects.OverlayEffect
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var s: Settings
    private lateinit var renderer: StampRenderer
    private lateinit var loc: LocationHelper

    private lateinit var viewArea: FrameLayout
    private lateinit var stage: FrameLayout
    private lateinit var bottomPanel: LinearLayout
    private lateinit var galleryLabel: TextView
    private lateinit var frame: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var stampView: StampView
    private lateinit var grid: GridOverlay
    private lateinit var shutter: ShutterView
    private lateinit var zoomBar: LinearLayout
    private lateinit var zoomBig: TextView
    private lateinit var countdown: TextView
    private lateinit var focusRing: View
    private lateinit var flashOverlay: View
    private lateinit var thumb: ImageView
    private lateinit var btnFlash: ImageButton
    private lateinit var btnSwitch: ImageButton
    private lateinit var txtRatio: TextView
    private lateinit var txtTimer: TextView
    private lateinit var icTimer: ImageView
    private lateinit var recBox: View
    private lateinit var recTime: TextView
    private lateinit var modeVideo: TextView
    private lateinit var modePhoto: TextView

    private var provider: ProcessCameraProvider? = null
    private var extensions: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var overlayEffect: OverlayEffect? = null
    private var recording: Recording? = null
    private var recStart = 0L
    private var videoRotation = Surface.ROTATION_0
    private var effectOnPreview = false
    // ---- Chống đứng camera ----
    @Volatile private var lastFrameAt = 0L        // thời điểm khung hình video gần nhất (nhịp tim)
    private var safeVideo = false                 // đã gặp lỗi: quay video chế độ an toàn (1080p, 30fps, không chống rung)
    private var videoZoomLimit = Float.MAX_VALUE  // máy không chịu zoom cao khi quay → giới hạn
    private var lastRecover = 0L
    private var bindSeq = 0
    private var panelOverlay = false      // thanh dưới đang phủ (trong suốt) lên khung ảnh
    private var fullQ = 2f                // tỉ lệ cao/rộng của tỉ lệ "Full" (theo màn hình)
    // Lớp chữ video vẽ sẵn thành ảnh, chỉ vẽ lại khi đổi phút / đổi địa chỉ → không nháy
    @Volatile private var videoStampCache: Bitmap? = null
    @Volatile private var videoStampKey = ""

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var videoMode = false
    private var rotation = Surface.ROTATION_0
    private var gpsAddr = ""
    // Các dòng thêm / mẫu / màu của dấu giờ, đọc sẵn một lần (video gọi mỗi khung hình)
    private var stampExtras: List<String> = emptyList()
    private var stampArt = ""
    private var stampTemplate = "time"
    private var stampBadge = "Điểm danh"
    private var stampColor = Color.WHITE
    private var stampNote = ""
    private var stampFont = "barlow"
    private var busy = false
    private var counting = false
    private var supportedModes = listOf<String>()

    private var zoomMin = 1f
    private var zoomMax = 1f
    private var zoomNow = 1f            // mức zoom người dùng thấy (= zoom phần cứng × zoom số)
    private var digitalExt = 1f         // zoom số (cắt ảnh) khi vượt mức tối đa camera cho phép
    private var digitalHintShown = false

    private val main = Handler(Looper.getMainLooper())
    private val overlayThread = HandlerThread("stamp-overlay").apply { start() }
    private val overlayHandler by lazy { Handler(overlayThread.looper) }
    private val sound = MediaActionSound()

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.CAMERA] == true || has(Manifest.permission.CAMERA)) startCamera()
        else toast("Cần quyền Camera để chụp ảnh")
        if (loc.hasPermission()) loc.start()
        lastFrameAt = 0L
        main.removeCallbacks(watchdog); main.postDelayed(watchdog, 3000)
    }

    // ---------------------------------------------------------------- vòng đời

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        s = Settings(this)
        renderer = StampRenderer(this)

        // Android 15 bắt app vẽ tràn dưới thanh thông báo: chừa chỗ cho thanh thông báo và thanh điều hướng
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, 0)
            findViewById<View>(R.id.bottomPanel).let { p -> p.setPadding(p.paddingLeft, p.paddingTop, p.paddingRight, dp(10f).toInt() + b.bottom) }
            insets
        }

        loc = LocationHelper(this, s) { a -> onNewAddress(a) }

        bindViews()
        stampView.renderer = renderer
        stampView.dataProvider = { stampData() }
        refreshStamp()
        sound.load(MediaActionSound.SHUTTER_CLICK)
        sound.load(MediaActionSound.START_VIDEO_RECORDING)
        sound.load(MediaActionSound.STOP_VIDEO_RECORDING)

        viewArea.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutFrame() }
        bottomPanel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutFrame() }
        setupGestures()
        applyUi()
        restoreThumb()

        val need = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) need += Manifest.permission.WRITE_EXTERNAL_STORAGE
        val missing = need.filter { !has(it) }
        if (missing.isEmpty()) startCamera() else permLauncher.launch(missing.toTypedArray())
    }

    private val orientationListener by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                val r = when (o) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                if (r != rotation) {
                    rotation = r
                    imageCapture?.targetRotation = r
                    if (recording == null) videoCapture?.targetRotation = r
                }
                // Hướng chữ + icon: chỉ đổi khi đã nghiêng rõ (cách ranh giới ≥ 10°) để không giật qua lại
                val cand = ((o + 45) / 90 % 4) * 90
                val dist = minOf(Math.abs(o - cand), 360 - Math.abs(o - cand))
                // Máy xoay theo chiều kim đồng hồ bao nhiêu độ thì chữ phải xoay ngược lại bấy nhiêu để đứng thẳng
                val target = (360 - cand) % 360
                if (dist <= 35) { pendingUiDeg = target; if (target != uiDeg) setUiOrientation(target) }
            }
        }
    }

    private var uiDeg = 0
    private var pendingUiDeg = 0   // hướng máy hiện tại (kể cả khi đang quay)

    /** Xoay khối chữ và các nút theo hướng cầm máy. Khi đang quay video giữ nguyên hướng lúc bắt đầu quay. */
    private fun setUiOrientation(deg: Int) {
        if (recording != null) return
        uiDeg = deg
        stampView.setOrientationDeg(deg)
        val views = mutableListOf<View>(btnFlash, btnSwitch, thumb, findViewById(R.id.btnSettings), findViewById(R.id.btnTimer),
            findViewById(R.id.btnRatio), findViewById(R.id.btnLoc), findViewById(R.id.btnEdit), findViewById(R.id.btnTemplate), zoomBig, countdown)
        for (i in 0 until zoomBar.childCount) views += zoomBar.getChildAt(i)
        for (v in views) rotateView(v, deg)
        placeSideButtons(deg)
    }

    /**
     * Cột nút Mẫu / Bút chì / Ghim: khi xoay ngang mà chân ảnh rơi vào cạnh phải (270°) thì chuyển cột nút sang
     * cạnh trái, để không đè lên chữ.
     */
    private fun placeSideButtons(deg: Int) {
        val left = deg == 270
        for (id in listOf(R.id.btnLoc, R.id.btnEdit, R.id.btnTemplate)) {
            val b = findViewById<View>(id)
            val lp = b.layoutParams as FrameLayout.LayoutParams
            val g = Gravity.BOTTOM or (if (left) Gravity.START else Gravity.END)
            if (lp.gravity == g) continue
            lp.gravity = g
            lp.marginStart = if (left) dp(4f).toInt() else 0
            lp.marginEnd = if (left) 0 else dp(4f).toInt()
            b.alpha = 0f
            b.layoutParams = lp
            b.animate().alpha(1f).setDuration(220).start()
        }
    }

    private fun rotateView(v: View, deg: Int) {
        val cur = v.rotation
        val delta = ((deg - cur) % 360f + 540f) % 360f - 180f
        v.animate().cancel()
        v.animate().rotation(cur + delta).setDuration(260).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    override fun onResume() {
        super.onResume()
        orientationListener.enable()
        if (loc.hasPermission()) loc.start()
    }

    override fun onPause() {
        orientationListener.disable()
        main.removeCallbacks(watchdog)
        loc.stop()
        if (recording != null) stopRecording()
        super.onPause()
    }

    override fun onDestroy() {
        overlayEffect?.close()
        overlayThread.quitSafely()
        sound.release()
        super.onDestroy()
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun dp(v: Float) = v * resources.displayMetrics.density

    // ---------------------------------------------------------------- giao diện

    private fun bindViews() {
        viewArea = findViewById(R.id.viewArea)
        stage = findViewById(R.id.stage)
        bottomPanel = findViewById(R.id.bottomPanel)
        galleryLabel = findViewById(R.id.galleryLabel)
        frame = findViewById(R.id.frame)
        previewView = findViewById(R.id.previewView)
        stampView = findViewById(R.id.stamp)
        grid = findViewById(R.id.grid)
        shutter = findViewById(R.id.shutter)
        zoomBar = findViewById(R.id.zoomBar)
        zoomBig = findViewById(R.id.zoomBig)
        countdown = findViewById(R.id.countdown)
        focusRing = findViewById(R.id.focusRing)
        flashOverlay = findViewById(R.id.flashOverlay)
        thumb = findViewById(R.id.thumb)
        btnFlash = findViewById(R.id.btnFlash)
        btnSwitch = findViewById(R.id.btnSwitch)
        txtRatio = findViewById(R.id.txtRatio)
        txtTimer = findViewById(R.id.txtTimer)
        icTimer = findViewById(R.id.icTimer)
        recBox = findViewById(R.id.recBox)
        recTime = findViewById(R.id.recTime)
        modeVideo = findViewById(R.id.modeVideo)
        modePhoto = findViewById(R.id.modePhoto)

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        shutter.setOnClickListener { onShutter() }
        btnSwitch.setOnClickListener {
            if (recording != null) return@setOnClickListener
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            btnSwitch.animate().rotationBy(180f).setDuration(300).start()
            bindCamera()
        }
        // Flash: menu xổ xuống các chế độ đèn
        btnFlash.setOnClickListener { v ->
            val opts = if (videoMode) listOf(MenuOpt("off", "Tắt đèn", R.drawable.ic_flash_off), MenuOpt("torch", "Luôn sáng", R.drawable.ic_torch))
            else listOf(MenuOpt("off", "Tắt đèn", R.drawable.ic_flash_off), MenuOpt("auto", "Tự động", R.drawable.ic_flash_auto),
                MenuOpt("on", "Bật khi chụp", R.drawable.ic_flash_on), MenuOpt("torch", "Luôn sáng", R.drawable.ic_torch))
            DropMenu.show(v, opts, s.flash) { id -> s.flash = id; applyFlash(); applyUi() }
        }
        findViewById<View>(R.id.btnTimer).setOnClickListener {
            val order = listOf("0", "3", "5", "10")
            s.timer = order[(order.indexOf(s.timer) + 1) % order.size]
            applyUi()
        }
        // Tỉ lệ: menu xổ xuống. Ảnh và video có đủ 4 tỉ lệ, nhớ riêng (ảnh mặc định 3:4, video mặc định 9:16)
        findViewById<View>(R.id.btnRatio).setOnClickListener { v ->
            if (recording != null) return@setOnClickListener
            val opts = listOf(MenuOpt("3:4", "3:4", R.drawable.ic_ratio_34), MenuOpt("9:16", "9:16", R.drawable.ic_ratio_916),
                MenuOpt("1:1", "1:1", R.drawable.ic_ratio_11), MenuOpt("full", "Full màn hình", R.drawable.ic_ratio_full))
            DropMenu.show(v, opts, curRatio()) { id ->
                if (id != curRatio()) {
                    if (videoMode) s.vRatio = id else s.ratio = id
                    applyUi(); bindCamera()
                }
            }
        }
        findViewById<View>(R.id.btnSettings).setOnClickListener {
            if (recording != null) return@setOnClickListener
            SettingsDialog(this, s, supportedModes, qualityInfo()) { keys -> onSettingsSaved(keys) }.show()
        }
        findViewById<View>(R.id.btnLoc).setOnClickListener { editAddress() }
        findViewById<View>(R.id.btnEdit).setOnClickListener { openQuickEdit() }
        findViewById<View>(R.id.btnTemplate).setOnClickListener { if (recording == null) openTemplates() }
        findViewById<View>(R.id.btnGallery).setOnClickListener { openGallery() }
        modeVideo.setOnClickListener { setMode(true) }
        modePhoto.setOnClickListener { setMode(false) }
    }

    private fun onSettingsSaved(keys: Set<String>) {
        val rebind = setOf("photoRes", "ratio", "vRatio", "captureMode", "hq", "vidRes", "fps", "stab", "vBitrate")
        if (keys.any { it in rebind } || ("stamp" in keys && videoMode)) bindCamera()
        else if ("flash" in keys) applyFlash()
        applyUi()
        if (keys.isNotEmpty()) toast("Đã lưu cài đặt")
    }


    private fun setMode(video: Boolean) {
        if (recording != null || video == videoMode) return
        videoMode = video
        if (video && s.flash in listOf("auto", "on")) s.flash = "off"
        applyUi(); bindCamera()
    }

    private fun applyUi() {
        btnFlash.setImageResource(when (s.flash) {
            "auto" -> R.drawable.ic_flash_auto; "on" -> R.drawable.ic_flash_on
            "torch" -> R.drawable.ic_torch; else -> R.drawable.ic_flash_off
        })
        txtRatio.text = curRatio().let { if (it == "full") "Full" else it }
        if (s.timer == "0") { icTimer.visibility = View.VISIBLE; txtTimer.visibility = View.GONE }
        else { icTimer.visibility = View.GONE; txtTimer.visibility = View.VISIBLE; txtTimer.text = "${s.timer}s" }
        grid.visibility = if (s.grid) View.VISIBLE else View.GONE
        stampView.visibility = if (s.stamp && !(videoMode && effectOnPreview)) View.VISIBLE else View.INVISIBLE
        shutter.videoMode = videoMode
        styleBottom()
        stampView.invalidate()
        layoutFrame()
    }

    /** Theo tỉ lệ, giống nhau cho ảnh và video:
     *  3:4 / 1:1 → thanh dưới nền trắng, khung nằm gọn phía trên.
     *  9:16 / Full → thanh dưới trong suốt, chữ trắng, phủ lên khung như app mẫu. */
    private fun styleBottom() {
        val v = panelOverlay
        val ink = if (v) Color.WHITE else 0xFF111111.toInt()
        val dim = if (v) 0xB3FFFFFF.toInt() else 0xFFAAAAAA.toInt()
        bottomPanel.setBackgroundColor(if (v) Color.TRANSPARENT else Color.WHITE)
        stage.setBackgroundColor(if (v) Color.BLACK else Color.WHITE)
        modeVideo.setTextColor(if (videoMode) ink else dim)
        modePhoto.setTextColor(if (!videoMode) ink else dim)
        for (t in listOf(modeVideo, modePhoto, galleryLabel)) {
            if (v) t.setShadowLayer(6f, 0f, 1f, 0x99000000.toInt()) else t.setShadowLayer(0f, 0f, 0f, 0)
        }
        galleryLabel.setTextColor(if (v) Color.WHITE else 0xFF444444.toInt())
        btnSwitch.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (v) 0x59000000 else 0xFFF1F1F1.toInt()) }
        btnSwitch.imageTintList = ColorStateList.valueOf(ink)
        zoomBar.background = GradientDrawable().apply { cornerRadius = dp(30f); setColor(if (v) 0x59000000 else 0xFFF1F1F1.toInt()) }
        // Ảnh nhỏ cắt theo khung bo góc, viền vẽ đè lên trên → không còn góc vuông lòi ra
        thumb.background = GradientDrawable().apply { cornerRadius = dp(10f); setColor(0xFFEEEEEE.toInt()) }
        thumb.foreground = GradientDrawable().apply { cornerRadius = dp(10f); setColor(Color.TRANSPARENT); setStroke(dp(2f).toInt(), ink) }
        thumb.clipToOutline = true
        thumb.setPadding(0, 0, 0, 0)
        shutter.light = v
        shutter.videoMode = videoMode
        buildZoomBar()
    }

    /** Tỉ lệ đang dùng: chế độ video dùng tỉ lệ video, chế độ ảnh dùng tỉ lệ ảnh. */
    private fun curRatio(): String = if (videoMode) s.vRatio else s.ratio

    /** Khung ngắm đúng tỉ lệ sẽ lưu (3:4, 9:16, 1:1, Full), rộng hết 2 bên, đặt sát mép trên.
     *  Ảnh và video giống nhau; 9:16 / Full thì thanh dưới trong suốt phủ lên khung. */
    private fun layoutFrame() {
        val aw = viewArea.width
        val full = viewArea.height
        if (aw == 0 || full <= 0) return
        val free = full - bottomPanel.height
        fullQ = full.toFloat() / aw
        // Khung luôn rộng hết 2 bên màn hình; tỉ lệ Full kéo hết chiều cao
        val cr = curRatio()
        val q = when (cr) { "9:16" -> 16f / 9f; "1:1" -> 1f; "full" -> fullQ; else -> 4f / 3f }
        val w = aw
        val h = min(full, (aw * q).toInt())
        val lp = frame.layoutParams as FrameLayout.LayoutParams
        if (lp.width != w || lp.height != h) {
            lp.width = w; lp.height = h
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            frame.layoutParams = lp
        }
        // Khung cao chạm xuống thanh công cụ → thanh công cụ trong suốt, phủ lên ảnh (như app mẫu)
        val ov = cr == "9:16" || cr == "full"
        if (ov != panelOverlay) { panelOverlay = ov; styleBottom() }
        val overlap = max(0, h - free)
        // 3:4 / 1:1 (ảnh và video): thanh trắng che mép dưới vài px → đẩy chữ lên cho khỏi bị che.
        // 9:16 / Full: chữ nằm sát góc thật của khung (đúng chỗ sẽ in lên ảnh/video), cả khi cầm dọc lẫn ngang.
        stampView.bottomInset = if (ov) 0 else overlap
        val mb = overlap + dp(10f).toInt()
        for ((id, extra) in listOf(R.id.btnLoc to 0, R.id.btnEdit to dp(52f).toInt(), R.id.btnTemplate to dp(104f).toInt())) {
            val b = findViewById<View>(id)
            val lp2 = b.layoutParams as FrameLayout.LayoutParams
            if (lp2.bottomMargin != mb + extra) { lp2.bottomMargin = mb + extra; b.layoutParams = lp2 }
        }
    }

    // ---- Khóa địa chỉ khi đang quay video ----
    private var recAddr: String? = null          // địa chỉ cố định trong lúc quay
    private var recAnchor: Location? = null      // vị trí lúc bấm quay
    private val REC_MOVE_LIMIT = 300f             // đi xa hơn 300 m mới đổi địa chỉ

    private fun onNewAddress(a: String) {
        gpsAddr = a
        if (recording != null) {
            val anchor = recAnchor; val cur = loc.last
            if (anchor == null && cur != null) recAnchor = cur
            // Đang quay: chỉ đổi địa chỉ khi đã đi xa khỏi chỗ bắt đầu quay
            if (recAddr.isNullOrEmpty() || (anchor != null && cur != null && anchor.distanceTo(cur) > REC_MOVE_LIMIT)) {
                recAddr = a; recAnchor = cur
            }
        }
        stampView.invalidate()
    }

    private fun stampData(): StampData {
        val live = s.manualAddr.trim().ifEmpty { gpsAddr.ifEmpty { "Đang lấy vị trí…" } }
        val addr = if (!s.showAddr) "" else if (recording != null && !recAddr.isNullOrEmpty() && s.manualAddr.isBlank()) recAddr!! else live
        return StampData.now(addr).copy(extras = stampExtras, art = stampArt, template = stampTemplate, badge = stampBadge, color = stampColor, note = stampNote, timeFont = stampFont)
    }

    /** Đọc lại cài đặt dấu giờ sau khi sửa ở Sửa Nhanh / Mẫu. */
    private fun refreshStamp() {
        val ex = mutableListOf<String>()
        fun f(k: String, label: String) { val v = s.fieldText(k); if (s.fieldOn(k) && v.isNotBlank()) ex += "$label: $v" }
        f("company", "Công ty")
        f("name", "Họ tên")
        for (c in s.customFields) if (c.on && (c.value.isNotBlank() || c.label.isNotBlank())) ex += if (c.label.isBlank()) c.value else if (c.value.isBlank()) c.label else "${c.label}: ${c.value}"
        stampExtras = ex
        stampNote = if (s.fieldOn("note") && s.fieldText("note").isNotBlank()) "Ghi chú: ${s.fieldText("note")}" else ""
        stampFont = s.timeFont
        stampArt = if (s.fieldOn("art")) s.fieldText("art") else ""
        stampTemplate = s.template
        stampBadge = s.badge.ifBlank { "Điểm danh" }
        stampColor = s.textColor
        applyUi()
    }

    private fun openQuickEdit() {
        if (recording != null) return
        QuickEditSheet(this, s, renderer, { refreshStamp() }, { openTemplates() }).show()
    }

    private fun openTemplates() {
        TemplateSheet(this, s, renderer, { stampData() }, { refreshStamp(); if (videoMode) bindCamera() }).show()
    }

    private fun editAddress() {
        val input = EditText(this).apply {
            setText(s.manualAddr); hint = "Để trống = tự động theo GPS"; minLines = 2
        }
        val pad = dp(20f).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Địa chỉ trên ảnh")
            .setMessage(if (gpsAddr.isNotEmpty()) "GPS: $gpsAddr" else "Chưa có vị trí GPS")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ -> s.manualAddr = input.text.toString(); stampView.invalidate() }
            .setNeutralButton("Lấy lại GPS") { _, _ ->
                s.manualAddr = ""; toast("Đang lấy vị trí…")
                if (loc.hasPermission()) loc.refresh() else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                stampView.invalidate()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    // ---------------------------------------------------------------- camera

    private fun startCamera() {
        val f = ProcessCameraProvider.getInstance(this)
        f.addListener({
            provider = f.get()
            try {
                val ef = ExtensionsManager.getInstanceAsync(this, provider!!)
                ef.addListener({
                    extensions = try { ef.get() } catch (e: Exception) { null }
                    detectModes()
                    bindCamera()
                }, ContextCompat.getMainExecutor(this))
            } catch (e: Exception) {
                bindCamera()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun detectModes() {
        val em = extensions ?: return
        val sel = CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build()
        val list = mutableListOf<String>()
        try {
            if (em.isExtensionAvailable(sel, ExtensionMode.AUTO)) list += "auto"
            if (em.isExtensionAvailable(sel, ExtensionMode.HDR)) list += "hdr"
            if (em.isExtensionAvailable(sel, ExtensionMode.NIGHT)) list += "night"
        } catch (_: Exception) { }
        supportedModes = list
    }

    private fun bindCamera(simple: Boolean = false) {
        val cp = provider ?: return
        cp.unbindAll()
        overlayEffect?.close(); overlayEffect = null
        camera = null; imageCapture = null; videoCapture = null; effectOnPreview = false
        vOutW = 0; vOutH = 0
        digitalExt = 1f; previewView.scaleX = 1f; previewView.scaleY = 1f; zoomNow = 1f

        var selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        try {
            if (!cp.hasCamera(selector)) {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            }
        } catch (_: Exception) { }

        // 9:16 và Full lấy luồng 16:9; 3:4 và 1:1 lấy luồng 4:3 (1:1 cắt vuông từ 4:3 → giữ nhiều điểm ảnh nhất)
        val cr = curRatio()
        val wide = cr == "9:16" || cr == "full"
        val ratio = if (wide) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val ratioStrategy = AspectRatioStrategy(ratio, AspectRatioStrategy.FALLBACK_RULE_AUTO)

        val preview = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratioStrategy).build())
            .build()
        preview.setSurfaceProvider(previewView.surfaceProvider)

        try {
            if (!videoMode) {
                // Chế độ HDR / Đêm của chính hãng (nếu máy hỗ trợ)
                val mode = when (s.captureMode) { "hdr" -> ExtensionMode.HDR; "night" -> ExtensionMode.NIGHT; "auto" -> ExtensionMode.AUTO; else -> ExtensionMode.NONE }
                val em = extensions
                var usingExt = false
                if (!simple && mode != ExtensionMode.NONE && em != null && em.isExtensionAvailable(selector, mode)) {
                    selector = em.getExtensionEnabledCameraSelector(selector, mode); usingExt = true
                }
                val rs = ResolutionSelector.Builder().setAspectRatioStrategy(ratioStrategy)
                when (s.photoRes) {
                    "12" -> rs.setResolutionStrategy(ResolutionStrategy(if (wide) Size(4000, 2250) else Size(4000, 3000), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    "8" -> rs.setResolutionStrategy(ResolutionStrategy(if (wide) Size(3264, 1836) else Size(3264, 2448), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    else -> {
                        rs.setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        // Cho phép dùng độ phân giải cao nhất của cảm biến (50MP, 108MP...)
                        if (!simple && !usingExt) rs.setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                    }
                }
                val ic = ImageCapture.Builder()
                    .setCaptureMode(if (s.hq) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setJpegQuality(100)
                    .setFlashMode(flashMode())
                    .setTargetRotation(rotation)
                    .setResolutionSelector(rs.build())
                    .build()
                imageCapture = ic
                camera = cp.bindToLifecycle(this, selector, preview, ic)
            } else {
                val q = if (safeVideo && s.vidRes == "uhd") Quality.FHD else when (s.vidRes) { "hd" -> Quality.HD; "uhd" -> Quality.UHD; else -> Quality.FHD }
                val rb = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                    .setAspectRatio(ratio)
                // Bitrate cao: video nét hơn, ít vỡ hình khi cảnh chuyển động (file nặng hơn)
                if (s.vBitrate == "high") rb.setTargetVideoEncodingBitRate(videoBitrate(q, !simple && !safeVideo && s.fps == "60"))
                val recorder = rb.build()
                val vb = VideoCapture.Builder(recorder).setTargetRotation(rotation)
                if (!simple && !safeVideo) {
                    if (s.fps == "60") vb.setTargetFrameRate(Range(60, 60))
                    if (s.stab) vb.setVideoStabilizationEnabled(true)
                }
                val vc = vb.build()
                videoCapture = vc
                val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(vc)
                // 1:1 và Full: camera không có sẵn luồng video tỉ lệ này → cắt giữa khung bằng ViewPort
                // (video lưu ra đúng tỉ lệ, khung ngắm cũng cắt y hệt)
                val crop = videoCropAspect(cr)
                videoCrop = crop
                if (crop > 0f) {
                    group.setViewPort(ViewPort.Builder(Rational(1000, Math.round(1000f / crop)), Surface.ROTATION_0)
                        .setScaleType(ViewPort.FILL_CENTER).build())
                }
                if (s.stamp) {
                    // Dấu giờ được vẽ thẳng vào từng khung hình video
                    // Bình thường chỉ vẽ lên video (khung ngắm đã có lớp chữ riêng).
                    // Dự phòng: vẽ lên cả khung ngắm lẫn video nếu máy không hỗ trợ cách trên.
                    val targets = if (simple) CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE else CameraEffect.VIDEO_CAPTURE
                    effectOnPreview = simple
                    val fx = OverlayEffect(targets, 0, overlayHandler) { e -> Log.e("CameraGio", "overlay", e) }
                    fx.setOnDrawListener { fr -> drawVideoStamp(fr); true }
                    overlayEffect = fx
                    group.addEffect(fx)
                }
                camera = cp.bindToLifecycle(this, selector, group.build())
            }
        } catch (e: Exception) {
            Log.e("CameraGio", "bind failed", e)
            if (!simple) {
                if (videoMode && s.fps == "60") toast("Máy không hỗ trợ 60fps ở độ phân giải này")
                bindCamera(simple = true); return
            }
            toast("Không mở được camera: ${e.message}")
            return
        }
        observeZoom()
        // Mở lại camera (đổi cam trước/sau, ảnh/video, cài đặt) luôn bắt đầu ở 1×
        zoomNow = 1f
        camera?.cameraControl?.setZoomRatio(1f)
        buildZoomBar()
        watchCamera()
        applyFlash()
        applyUi()
    }

    /**
     * Theo dõi camera: nếu báo lỗi nặng, hoặc hình đứng (không có khung hình mới), tự khởi động lại.
     * Hay gặp khi quay 4K/60fps rồi zoom 5×/10× sang ống kính tele không hỗ trợ cấu hình đó.
     */
    private fun watchCamera() {
        val cam = camera ?: return
        val seq = ++bindSeq
        lastFrameAt = 0L
        cam.cameraInfo.cameraState.removeObservers(this)
        cam.cameraInfo.cameraState.observe(this) { st ->
            if (seq == bindSeq && st.error?.type == CameraState.ErrorType.CRITICAL) recoverCamera("lỗi camera")
        }
        // Khung ngắm phải chạy trong 4 giây sau khi mở, không thì mở lại
        main.postDelayed({
            if (seq == bindSeq && !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                previewView.previewStreamState.value != PreviewView.StreamState.STREAMING) recoverCamera("không lên hình")
        }, 4000)
    }

    private val watchdog = object : Runnable {
        override fun run() {
            val t = lastFrameAt
            if (videoMode && t > 0 && SystemClock.elapsedRealtime() - t > 2500 &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) recoverCamera("đứng hình")
            main.postDelayed(this, 1000)
        }
    }

    private fun recoverCamera(why: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRecover < 3000 || isFinishing) return
        lastRecover = now
        Log.w("CameraGio", "recover: $why, zoom=$zoomNow")
        lastFrameAt = 0L
        if (recording != null) stopRecording()
        if (videoMode) {
            if (safeVideo && zoomNow > 2.01f) {
                // Đã an toàn mà vẫn đứng khi zoom xa → máy không quay được ở mức zoom này
                videoZoomLimit = max(2f, zoomNow / 2f)
                toast("Máy không quay được ở mức zoom này, giới hạn ${fmt(videoZoomLimit)}×")
            } else {
                safeVideo = true
                toast("Camera bị đứng, đang mở lại (1080p 30fps)…")
            }
        } else toast("Camera bị đứng, đang mở lại…")
        recoverCount = if (now - firstRecover < 20_000) recoverCount + 1 else 1
        if (recoverCount == 1) firstRecover = now
        if (recoverCount >= 2) { restartApp(); return }   // mở lại không được → khởi động lại app (giải phóng camera)
        main.postDelayed({ bindCamera(simple = true) }, 300)
    }

    private var recoverCount = 0
    private var firstRecover = 0L

    /** Camera của máy bị treo hẳn: tắt app (giải phóng camera) rồi tự mở lại qua RestartActivity. */
    private fun restartApp() {
        toast("Camera bị treo, đang khởi động lại app…")
        try { provider?.unbindAll() } catch (_: Exception) { }
        startActivity(Intent(this, RestartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        main.postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 250)
    }


    private fun flashMode() = when (s.flash) {
        "auto" -> ImageCapture.FLASH_MODE_AUTO; "on" -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF
    }

    private fun applyFlash() {
        imageCapture?.flashMode = flashMode()
        val cam = camera ?: return
        if (cam.cameraInfo.hasFlashUnit()) cam.cameraControl.enableTorch(s.flash == "torch")
    }

    // ---------------------------------------------------------------- zoom, lấy nét

    private fun observeZoom() {
        val cam = camera ?: return
        cam.cameraInfo.zoomState.removeObservers(this)
        // Chỉ lấy khoảng zoom máy cho phép. Không ghi đè mức zoom đang chọn bằng giá trị camera báo về
        // (giá trị đó luôn trễ hơn thao tác → trước đây làm zoom nhảy qua lại khi kéo 2 ngón).
        cam.cameraInfo.zoomState.observe(this) { z ->
            zoomMin = z.minZoomRatio; zoomMax = z.maxZoomRatio
        }
    }

    private fun fmt(z: Float): String {
        val r = Math.round(z * 10) / 10f
        val t = if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
        return if (t.startsWith("0.")) t.substring(1) else t
    }

    /** Nút zoom cố định, không đổi theo lúc (cả ảnh lẫn video):
     *  cam sau .6 · 1 · 2 · 5 · 10, cam trước 1 · 2 · 5. Mức khác (vd 3×, 15×) thì kéo 2 ngón trên khung ngắm. */
    private fun zoomStops(): List<Float> =
        if (lensFacing == CameraSelector.LENS_FACING_FRONT) listOf(1f, 2f, 5f) else listOf(0.6f, 1f, 2f, 5f, 10f)

    private fun buildZoomBar() {
        val stops = zoomStops()
        zoomBar.visibility = View.VISIBLE
        val active = stops.lastOrNull { it <= zoomNow + 0.01f } ?: stops.first()
        zoomBar.removeAllViews()
        val size = dp(40f).toInt()
        for (z in stops) {
            val on = z == active
            val tv = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = if (on) 14f else 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                text = if (on) fmt(zoomNow) + "×" else fmt(z)
                val blocked = videoMode && z > videoCap() + 0.01f
                val dark = panelOverlay    // thanh dưới trong suốt (9:16 / Full) → chữ trắng; nền trắng → chữ đen
                setTextColor(if (on) 0xFFF2B134.toInt() else if (blocked) (if (dark) 0x66FFFFFF else 0x55333333)
                             else if (dark) Color.WHITE else 0xFF333333.toInt())
                if (on) background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0xFF111111.toInt()) }
                setOnClickListener { setZoom(z, fromButton = true) }
            }
            val lp = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(3f).toInt(); marginEnd = dp(3f).toInt() }
            tv.rotation = uiDeg.toFloat()
            zoomBar.addView(tv, lp)
        }
    }

    /**
     * Quy tắc quay video: 60fps hoặc 4K chỉ chạy được trên ống kính chính.
     * Zoom từ 5× trở lên (chuyển sang ống kính tele) sẽ làm camera treo → chặn ở 4×.
     */
    private fun videoCap(): Float {
        var cap = videoZoomLimit
        if (videoMode && (s.fps == "60" || s.vidRes == "uhd")) cap = min(cap, 4f)
        return cap
    }
    private fun capReason(): String = listOfNotNull(if (s.fps == "60") "60fps" else null, if (s.vidRes == "uhd") "4K" else null).joinToString(" ")
    private var lastCapToast = 0L

    /** Mức zoom tối đa khi chụp ảnh: zoom phần cứng tối đa, thêm zoom số tới 3 lần (tối đa 60×). */
    private fun photoMax(): Float = max(zoomMax, min(zoomMax * 3f, 60f))

    private fun setZoom(z: Float, fromButton: Boolean = false) {
        val cam = camera ?: return
        // Lấy khoảng zoom mới nhất của camera đang mở (vừa đổi cam thì giá trị cũ có thể còn của cam kia)
        cam.cameraInfo.zoomState.value?.let { zoomMin = it.minZoomRatio; zoomMax = it.maxZoomRatio }
        if (fromButton && z < zoomMin - 0.01f) toast("Ở cài đặt này camera không cho dùng ${fmt(z)}× – thấp nhất ${fmt(zoomMin)}×")
        val cap = if (videoMode) min(zoomMax, videoCap()) else photoMax()
        if (videoMode && z > cap + 0.01f) {
            val now = SystemClock.elapsedRealtime()
            if (fromButton || now - lastCapToast > 2500) {
                lastCapToast = now
                val why = capReason()
                toast(if (why.isNotEmpty() && cap < zoomMax) "Không thể quay video $why ở ${fmt(z)}× – tối đa ${fmt(cap)}×. Chọn 1080p 30fps trong Cài đặt để zoom xa hơn."
                      else "Quay video tối đa ${fmt(cap)}× (mức camera cho phép app ngoài dùng)")
            }
            if (fromButton) return          // bấm nút vượt giới hạn: không đổi zoom
        }
        val v = z.coerceIn(zoomMin, cap)
        // Phần cứng zoom tới mức tối đa; phần vượt quá làm bằng zoom số (phóng khung ngắm + cắt ảnh khi chụp)
        val hw = min(v, zoomMax)
        digitalExt = if (videoMode) 1f else max(1f, v / hw)
        cam.cameraControl.setZoomRatio(hw)
        previewView.scaleX = digitalExt; previewView.scaleY = digitalExt
        zoomNow = v
        if (digitalExt > 1.01f && !digitalHintShown) {
            digitalHintShown = true
            toast("Trên ${fmt(zoomMax)}× là zoom số (cắt ảnh), ảnh sẽ kém nét hơn")
        }
        buildZoomBar()
        zoomBig.text = fmt(v) + "×"
        zoomBig.animate().cancel(); zoomBig.alpha = 0.9f
        zoomBig.animate().alpha(0f).setStartDelay(500).setDuration(300).start()
    }


    @SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        val scale = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                setZoom(zoomNow * d.scaleFactor); return true
            }
        })
        var downTime = 0L
        previewView.setOnTouchListener { _, ev ->
            scale.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> downTime = SystemClock.uptimeMillis()
                MotionEvent.ACTION_UP -> if (!scale.isInProgress && ev.pointerCount == 1 && SystemClock.uptimeMillis() - downTime < 300) focusAt(ev.x, ev.y)
            }
            true
        }
    }

    private fun focusAt(x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS).build()
        try { cam.cameraControl.startFocusAndMetering(action) } catch (_: Exception) { }
        focusRing.x = x - focusRing.width / 2f
        focusRing.y = y - focusRing.height / 2f
        focusRing.animate().cancel()
        focusRing.alpha = 1f; focusRing.scaleX = 1.3f; focusRing.scaleY = 1.3f
        focusRing.animate().scaleX(1f).scaleY(1f).setDuration(200).withEndAction {
            focusRing.animate().alpha(0f).setStartDelay(800).setDuration(300).start()
        }.start()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (s.volumeKey && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (event?.repeatCount == 0) onShutter()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---------------------------------------------------------------- chụp ảnh

    private fun onShutter() {
        if (videoMode) { if (recording != null) stopRecording() else startRecording(); return }
        if (busy || counting) return
        val sec = s.timer.toIntOrNull() ?: 0
        if (sec > 0) {
            counting = true
            countdown.visibility = View.VISIBLE
            for (i in 0 until sec) main.postDelayed({ countdown.text = (sec - i).toString() }, i * 1000L)
            main.postDelayed({ countdown.visibility = View.GONE; counting = false; takePhoto() }, sec * 1000L)
        } else takePhoto()
    }

    private fun takePhoto() {
        val ic = imageCapture ?: return
        busy = true
        ic.targetRotation = rotation
        val data = stampData()
        val front = lensFacing == CameraSelector.LENS_FACING_FRONT
        val ext = digitalExt
        val location = loc.last
        ic.takePicture(ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureStarted() {
                if (s.sound) sound.play(MediaActionSound.SHUTTER_CLICK)
                flashOverlay.alpha = 0.8f
                flashOverlay.animate().alpha(0f).setDuration(250).start()
            }

            override fun onCaptureSuccess(image: ImageProxy) {
                val bytes: ByteArray
                val rot: Int
                try {
                    val buf = image.planes[0].buffer
                    bytes = ByteArray(buf.remaining()); buf.get(bytes)
                    rot = image.imageInfo.rotationDegrees
                } finally { image.close() }
                lifecycleScope.launch(Dispatchers.Default) {
                    val result = try { processAndSave(bytes, rot, front, data, location, ext) } catch (e: Throwable) { Log.e("CameraGio", "save", e); null }
                    withContext(Dispatchers.Main) {
                        busy = false
                        if (result == null) toast("Lỗi lưu ảnh")
                        else { thumb.setImageBitmap(result.second); s.lastUri = result.first.toString(); s.lastMime = "image/jpeg" }
                    }
                }
            }

            override fun onError(e: ImageCaptureException) {
                busy = false
                toast("Chụp lỗi: ${e.message}")
            }
        })
    }

    /** Xoay đúng chiều, cắt theo tỉ lệ, đóng dấu giờ, lưu JPEG chất lượng cao vào DCIM/TimeMark. */
    private fun processAndSave(bytes: ByteArray, rot: Int, front: Boolean, data: StampData, location: Location?, ext: Float = 1f): Pair<Uri, Bitmap> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > 60_000_000L) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalStateException("decode")

        val rw = if (rot % 180 == 0) src.width else src.height
        val rh = if (rot % 180 == 0) src.height else src.width
        val q = when (s.ratio) { "1:1" -> 1f; "9:16" -> 16f / 9f; "full" -> fullQ; else -> 4f / 3f }
        // Zoom số: chỉ giữ phần giữa ảnh (1/ext mỗi chiều)
        val ew = (rw / ext).toInt(); val eh = (rh / ext).toInt()
        val long = max(ew, eh); val short = min(ew, eh)
        val longC = min(long.toFloat(), short * q).toInt()
        val shortC = min(short.toFloat(), long / q).toInt()
        val outW = if (ew >= eh) longC else shortC
        val outH = if (ew >= eh) shortC else longC

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val m = Matrix()
        m.postRotate(rot.toFloat())
        val r = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()); m.mapRect(r)
        m.postTranslate(-r.left, -r.top)
        if (front && s.mirror) m.postScale(-1f, 1f, rw / 2f, 0f)
        m.postTranslate(-(rw - outW) / 2f, -(rh - outH) / 2f)
        c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        if (s.stamp) renderer.draw(c, outW, outH, data)

        val tmp = File(cacheDir, "cap_${System.currentTimeMillis()}.jpg")
        tmp.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, if (s.hq) 100 else 92, it) }
        val th = Bitmap.createScaledBitmap(out, 160, max(1, 160 * outH / outW), true)
        out.recycle()

        try {
            val ex = ExifInterface(tmp)
            val now = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
            ex.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, now)
            ex.setAttribute(ExifInterface.TAG_DATETIME, now)
            ex.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
            ex.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
            ex.setAttribute(ExifInterface.TAG_SOFTWARE, "Time Mark")
            ex.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            if (location != null && s.gpsInFile) ex.setGpsInfo(location)   // công tắc "Ghi tọa độ GPS vào file"
            ex.saveAttributes()
        } catch (e: Exception) { Log.w("CameraGio", "exif", e) }

        val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/TimeMark")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: throw IllegalStateException("insert")
        contentResolver.openOutputStream(uri)?.use { os -> tmp.inputStream().use { it.copyTo(os) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cv.clear(); cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            contentResolver.update(uri, cv, null, null)
        }
        tmp.delete()
        return uri to th
    }

    // ---------------------------------------------------------------- quay video

    /** Bitrate mục tiêu (bit/giây): 720p 12, 1080p 24, 4K 60 Mbps; 60fps gấp rưỡi. */
    private fun videoBitrate(q: Quality, fps60: Boolean): Int {
        val mbps = when (q) { Quality.UHD -> 60; Quality.HD -> 12; else -> 24 }
        return (if (fps60) mbps * 3 / 2 else mbps) * 1_000_000
    }

    /** Thông số camera đang thật sự dùng, hiện ở đầu trang Cài đặt. */
    private fun qualityInfo(): String {
        val lines = mutableListOf<String>()
        fun dims(w: Int, h: Int) = "${max(w, h)}×${min(w, h)}"
        if (!videoMode) {
            imageCapture?.resolutionInfo?.resolution?.let { r ->
                val mp = Math.round(r.width.toLong() * r.height / 1_000_000.0)
                lines += "Ảnh: cảm biến xuất ${mp}MP (${dims(r.width, r.height)}), cắt theo tỉ lệ ${if (s.ratio == "full") "Full" else s.ratio}"
            }
            lines += "JPEG: " + (if (s.hq) "chất lượng 100%" else "chất lượng 92% (bật Ưu tiên chất lượng để lưu 100%)")
        } else {
            val fps = if (safeVideo) "30" else s.fps
            val q = if (safeVideo && s.vidRes == "uhd") Quality.FHD else when (s.vidRes) { "hd" -> Quality.HD; "uhd" -> Quality.UHD; else -> Quality.FHD }
            val br = if (s.vBitrate == "high") "~${videoBitrate(q, !safeVideo && s.fps == "60") / 1_000_000} Mbps" else "bitrate mặc định"
            // Kích thước thật lấy từ khung hình video đang chạy (khi có dấu giờ); không có thì ghi mức đã chọn
            val size = if (vOutW > 0 && vOutH > 0) dims(vOutW, vOutH)
                       else when (q) { Quality.UHD -> "4K"; Quality.HD -> "720p"; else -> "1080p" }
            lines += "Video: $size · ${fps}fps · $br"
            if (safeVideo) lines += "Đang ở chế độ an toàn (1080p 30fps) do camera từng bị đứng"
        }
        lines += if (supportedModes.isEmpty()) "Xử lý ảnh riêng của hãng (HDR/Đêm/Tự động): máy không cho app ngoài dùng"
                 else "Xử lý ảnh riêng của hãng: có (${supportedModes.joinToString(", ") { when (it) { "auto" -> "Tự động"; "hdr" -> "HDR"; else -> "Đêm" } }}) – chọn ở Chế độ chụp"
        return lines.joinToString("\n")
    }

    /** Tỉ lệ rộng/cao (cầm dọc) cần cắt cho video; 0 = không cắt (3:4 và 9:16 lấy thẳng luồng camera). */
    private fun videoCropAspect(r: String): Float = when (r) {
        "1:1" -> 1f
        "full" -> 1f / fullQ
        else -> 0f
    }
    @Volatile private var videoCrop = 0f
    @Volatile private var vOutW = 0          // kích thước video thật (đọc từ khung hình), hiện ở Cài đặt
    @Volatile private var vOutH = 0

    private fun drawVideoStamp(fr: Frame) {
        lastFrameAt = SystemClock.elapsedRealtime()
        val c = fr.overlayCanvas
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (!s.stamp) return
        val w = fr.size.width; val h = fr.size.height
        val info = camera?.cameraInfo ?: return
        // Khung hình gốc của cảm biến thường nằm ngang: xoay lớp chữ cho đúng chiều video khi xem
        val rot = if (w > h) info.getSensorRotationDegrees(videoRotation) else 0
        // 1:1 / Full: video chỉ giữ phần giữa khung (ViewPort cắt giữa) → đặt chữ vào đúng phần được giữ
        var cw = w.toFloat(); var ch = h.toFloat()
        val crop = videoCrop
        if (crop > 0f) {
            val ba = if (w > h) 1f / crop else crop          // tỉ lệ rộng/cao của phần giữ lại, tính theo khung gốc
            if (cw / ch > ba) cw = ch * ba else ch = cw / ba
        }
        val cx = (w - cw) / 2f; val cy = (h - ch) / 2f
        val uw = (if (rot % 180 == 0) cw else ch).toInt()
        val uh = (if (rot % 180 == 0) ch else cw).toInt()
        if (uw <= 0 || uh <= 0) return
        vOutW = uw; vOutH = uh

        // Chỉ vẽ lại chữ khi nội dung đổi (sang phút mới, đổi địa chỉ); mỗi khung hình chỉ dán ảnh có sẵn
        val d = stampData()
        val key = "$d|$uw|$uh"
        var bmp = videoStampCache
        if (bmp == null || key != videoStampKey) {
            val nb = if (bmp != null && bmp.width == uw && bmp.height == uh) bmp.also { it.eraseColor(Color.TRANSPARENT) }
                     else Bitmap.createBitmap(uw, uh, Bitmap.Config.ARGB_8888)
            renderer.draw(Canvas(nb), uw, uh, d)
            bmp = nb; videoStampCache = nb; videoStampKey = key
        }

        c.save()
        val m = Matrix()
        m.postRotate(-rot.toFloat())
        val r = RectF(0f, 0f, uw.toFloat(), uh.toFloat()); m.mapRect(r)
        m.postTranslate(-r.left + cx, -r.top + cy)
        c.concat(m)
        c.drawBitmap(bmp!!, 0f, 0f, null)
        c.restore()
    }

    private val recTick = object : Runnable {
        override fun run() {
            val sec = (SystemClock.elapsedRealtime() - recStart) / 1000
            recTime.text = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
            main.postDelayed(this, 500)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRecording() {
        val vc = videoCapture ?: return
        videoRotation = rotation
        recAddr = gpsAddr.ifEmpty { null }; recAnchor = loc.last   // khóa địa chỉ từ lúc bấm quay
        vc.targetRotation = rotation
        val name = "VID_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/TimeMark")
        }
        val ob = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(cv)
        if (s.gpsInFile) loc.last?.let { ob.setLocation(it) }
        var pending = vc.output.prepareRecording(this, ob.build())
        if (has(Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(this)) { ev ->
            if (ev is VideoRecordEvent.Finalize) {
                if (!ev.hasError() || ev.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE) {
                    val uri = ev.outputResults.outputUri
                    s.lastUri = uri.toString(); s.lastMime = "video/mp4"
                    loadThumb(uri, true)
                    toast("Đã lưu video")
                } else toast("Lỗi quay video (${ev.error})")
            }
        }
        if (s.sound) sound.play(MediaActionSound.START_VIDEO_RECORDING)
        recStart = SystemClock.elapsedRealtime()
        shutter.recording = true
        recBox.visibility = View.VISIBLE
        setRecordingUi(true)
        main.post(recTick)
    }

    private fun stopRecording() {
        recAddr = null; recAnchor = null
        recording?.stop(); recording = null
        if (s.sound) sound.play(MediaActionSound.STOP_VIDEO_RECORDING)
        shutter.recording = false
        recBox.visibility = View.GONE
        setRecordingUi(false)
        main.removeCallbacks(recTick)
        recTime.text = "00:00"
        if (pendingUiDeg != uiDeg) setUiOrientation(pendingUiDeg)   // quay xong: chữ xoay về đúng hướng đang cầm
    }

    private fun setRecordingUi(on: Boolean) {
        val v = if (on) View.INVISIBLE else View.VISIBLE
        findViewById<View>(R.id.btnSettings).visibility = v
        findViewById<View>(R.id.topRight).visibility = v
        findViewById<View>(R.id.modes).visibility = v
        findViewById<View>(R.id.btnGallery).visibility = v
        btnSwitch.visibility = v
    }

    // ---------------------------------------------------------------- thư viện

    private fun restoreThumb() {
        val u = s.lastUri
        if (u.isNotEmpty()) loadThumb(Uri.parse(u), s.lastMime.startsWith("video"))
    }

    private fun loadThumb(uri: Uri, video: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            val bmp: Bitmap? = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) contentResolver.loadThumbnail(uri, Size(200, 200), null)
                else if (video) MediaMetadataRetriever().run { setDataSource(this@MainActivity, uri); val f = getFrameAtTime(0); release(); f }
                else contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 16 }) }
            } catch (e: Exception) { null }
            withContext(Dispatchers.Main) { if (bmp != null) thumb.setImageBitmap(bmp) }
        }
    }

    /** Mở ảnh / video vừa chụp bằng app mặc định của máy. */
    private fun openGallery() {
        val u = s.lastUri
        if (u.isNotEmpty()) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(u), s.lastMime.ifEmpty { "image/*" })
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                return
            } catch (_: Exception) { }
        }
        try {
            startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        } catch (_: Exception) { toast("Không tìm thấy app Thư viện ảnh") }
    }

}

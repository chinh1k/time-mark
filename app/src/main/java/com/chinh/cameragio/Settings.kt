package com.chinh.cameragio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Một dòng tự thêm ở mục "Tùy chỉnh" (VD "Mã NV: 123"). */
data class CustomField(val label: String, val value: String, val on: Boolean)

/** Toàn bộ cài đặt camera, lưu trong máy. */
class Settings(ctx: Context) {
    private val p = ctx.getSharedPreferences("camera_gio", Context.MODE_PRIVATE)

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun putStr(k: String, v: String) = p.edit().putString(k, v).apply()
    private fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun putBool(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    var photoRes: String
        get() = str("photoRes", "max")
        set(v) = putStr("photoRes", v)  // max | 12 | 8
    var ratio: String
        get() = str("ratio", "3:4")
        set(v) = putStr("ratio", v)  // 3:4 | 9:16 | 1:1 | full
    /** Tỉ lệ khung video, riêng với ảnh (mặc định 9:16). */
    var vRatio: String
        get() = str("vRatio", "9:16")
        set(v) = putStr("vRatio", v)  // 3:4 | 9:16 | 1:1 | full
    var captureMode: String
        get() = str("captureMode", "normal")
        set(v) = putStr("captureMode", v)  // normal | auto | hdr | night
    var hq: Boolean
        get() = bool("hq", true)
        set(v) = putBool("hq", v)
    var vidRes: String
        get() = str("vidRes", "fhd")
        set(v) = putStr("vidRes", v)  // hd | fhd | uhd
    var fps: String
        get() = str("fps", "30")
        set(v) = putStr("fps", v)  // 30 | 60
    /** Bitrate video: "high" = đặt bitrate cao (nét hơn, file nặng hơn), "std" = mặc định của máy. */
    var vBitrate: String
        get() = str("vBitrate", "high")
        set(v) = putStr("vBitrate", v)  // high | std
    var stab: Boolean
        get() = bool("stab", true)
        set(v) = putBool("stab", v)
    var flash: String
        get() = str("flash", "off")
        set(v) = putStr("flash", v)  // off | auto | on | torch
    var timer: String
        get() = str("timer", "0")
        set(v) = putStr("timer", v)  // 0 | 3 | 5 | 10
    var grid: Boolean
        get() = bool("grid", false)
        set(v) = putBool("grid", v)
    var sound: Boolean
        get() = bool("sound", true)
        set(v) = putBool("sound", v)
    var mirror: Boolean
        get() = bool("mirror", true)
        set(v) = putBool("mirror", v)
    var volumeKey: Boolean
        get() = bool("volumeKey", true)
        set(v) = putBool("volumeKey", v)
    var stamp: Boolean
        get() = bool("stamp", true)
        set(v) = putBool("stamp", v)
    var showAddr: Boolean
        get() = bool("showAddr", true)
        set(v) = putBool("showAddr", v)
    /** Ghi tọa độ GPS vào thông tin file ảnh/video (EXIF). Tắt thì gửi file đi không lộ vị trí chính xác. */
    var gpsInFile: Boolean
        get() = bool("gpsInFile", true)
        set(v) = putBool("gpsInFile", v)
    var manualAddr: String
        get() = str("manualAddr", "")
        set(v) = putStr("manualAddr", v)
    var lastAddr: String
        get() = str("lastAddr", "")
        set(v) = putStr("lastAddr", v)
    var lastLat: Float
        get() = p.getFloat("lastLat", 0f)
        set(v) = p.edit().putFloat("lastLat", v).apply()
    var lastLon: Float
        get() = p.getFloat("lastLon", 0f)
        set(v) = p.edit().putFloat("lastLon", v).apply()
    var lastUri: String
        get() = str("lastUri", "")
        set(v) = putStr("lastUri", v)
    var lastMime: String
        get() = str("lastMime", "")
        set(v) = putStr("lastMime", v)
    // ----- Dấu giờ: mẫu, các dòng thêm, màu chữ -----
    var template: String
        get() = str("template", "time")
        set(v) = putStr("template", v)
    var badge: String
        get() = str("badge", "Điểm danh")
        set(v) = putStr("badge", v)
    var timeFont: String
        get() = str("timeFont", "barlow:m")
        set(v) = putStr("timeFont", v)
    var textColor: Int
        get() = p.getInt("textColor", 0xFFFFFFFF.toInt())
        set(v) = p.edit().putInt("textColor", v).apply()

    fun fieldText(k: String) = str("f_$k", "")
    fun setFieldText(k: String, v: String) = putStr("f_$k", v)
    fun fieldOn(k: String) = bool("on_$k", false)
    fun setFieldOn(k: String, v: Boolean) = putBool("on_$k", v)

    var customFields: List<CustomField>
        get() = try {
            val a = JSONArray(str("custom", "[]"))
            (0 until a.length()).map { i -> a.getJSONObject(i).let { CustomField(it.optString("l"), it.optString("v"), it.optBoolean("o", true)) } }
        } catch (_: Exception) { emptyList() }
        set(list) {
            val a = JSONArray()
            for (f in list) a.put(JSONObject().put("l", f.label).put("v", f.value).put("o", f.on))
            putStr("custom", a.toString())
        }

    fun get(key: String): String = when (key) {
        "photoRes" -> photoRes
        "ratio" -> ratio
        "vRatio" -> vRatio
        "captureMode" -> captureMode
        "vidRes" -> vidRes
        "fps" -> fps
        "vBitrate" -> vBitrate
        "flash" -> flash
        "timer" -> timer
        else -> ""
    }

    fun set(key: String, v: String) {
        when (key) {
            "photoRes" -> photoRes = v
            "ratio" -> ratio = v
            "vRatio" -> vRatio = v
            "captureMode" -> captureMode = v
            "vidRes" -> vidRes = v
            "fps" -> fps = v
            "vBitrate" -> vBitrate = v
            "flash" -> flash = v
            "timer" -> timer = v
        }
    }

    fun getBool(key: String): Boolean = when (key) {
        "hq" -> hq
        "stab" -> stab
        "grid" -> grid
        "sound" -> sound
        "mirror" -> mirror
        "volumeKey" -> volumeKey
        "stamp" -> stamp
        "showAddr" -> showAddr
        "gpsInFile" -> gpsInFile
        else -> false
    }

    fun setBool(key: String, v: Boolean) {
        when (key) {
            "hq" -> hq = v
            "stab" -> stab = v
            "grid" -> grid = v
            "sound" -> sound = v
            "mirror" -> mirror = v
            "volumeKey" -> volumeKey = v
            "stamp" -> stamp = v
            "showAddr" -> showAddr = v
            "gpsInFile" -> gpsInFile = v
        }
    }
}

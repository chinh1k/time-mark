package com.chinh.cameragio

import android.content.Context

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
        set(v) = putStr("ratio", v)  // 3:4 | 9:16 | 1:1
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
    var manualAddr: String
        get() = str("manualAddr", "")
        set(v) = putStr("manualAddr", v)
    var lastAddr: String
        get() = str("lastAddr", "")
        set(v) = putStr("lastAddr", v)
    var lastUri: String
        get() = str("lastUri", "")
        set(v) = putStr("lastUri", v)
    var lastMime: String
        get() = str("lastMime", "")
        set(v) = putStr("lastMime", v)
    fun get(key: String): String = when (key) {
        "photoRes" -> photoRes
        "ratio" -> ratio
        "captureMode" -> captureMode
        "vidRes" -> vidRes
        "fps" -> fps
        "flash" -> flash
        "timer" -> timer
        else -> ""
    }

    fun set(key: String, v: String) {
        when (key) {
            "photoRes" -> photoRes = v
            "ratio" -> ratio = v
            "captureMode" -> captureMode = v
            "vidRes" -> vidRes = v
            "fps" -> fps = v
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
        }
    }
}

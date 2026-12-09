package com.chinh.cameragio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lấy vị trí nhanh và đổi ra địa chỉ tiếng Việt.
 * - Mở app: dùng ngay vị trí gần nhất hệ điều hành còn giữ; nếu vẫn ở chỗ cũ (< 300 m) thì hiện luôn địa chỉ đã lưu.
 * - Song song xin 1 vị trí mới tức thì (mạng / fused) rồi theo dõi GPS mỗi 2 giây khi app đang mở.
 */
class LocationHelper(
    private val ctx: Context,
    private val s: Settings,
    private val onAddress: (String) -> Unit
) {
    var last: Location? = null
        private set
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val main = Handler(Looper.getMainLooper())
    private val geoExec = Executors.newSingleThreadExecutor()
    private var lastGeocoded: Location? = null
    private var running = false
    private var geoSeq = 0

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { update(location) }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    fun hasPermission() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun providers(): List<String> {
        val all = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) all += LocationManager.FUSED_PROVIDER
        all += listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        return all.filter { p -> try { lm.allProviders.contains(p) && (p == LocationManager.PASSIVE_PROVIDER || lm.isProviderEnabled(p)) } catch (_: Exception) { false } }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission() || running) return
        running = true
        val ps = providers()

        // 1) Vị trí gần nhất hệ thống đang giữ → hiện ngay, không phải chờ
        var best: Location? = null
        for (p in ps) {
            try {
                val l = lm.getLastKnownLocation(p) ?: continue
                if (best == null || l.time > best.time) best = l
            } catch (_: Exception) { }
        }
        best?.let { b ->
            val cached = s.lastAddr
            if (cached.isNotEmpty() && s.lastLat != 0f) {
                val c = Location("cache").apply { latitude = s.lastLat.toDouble(); longitude = s.lastLon.toDouble() }
                if (c.distanceTo(b) < 300f) onAddress(cached)
            }
            update(b)
        }

        // 2) Xin 1 vị trí mới ngay lập tức (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (p in ps.filter { it != LocationManager.PASSIVE_PROVIDER && it != LocationManager.GPS_PROVIDER }) {
                try { lm.getCurrentLocation(p, null, ContextCompat.getMainExecutor(ctx)) { l -> if (l != null) update(l) } } catch (_: Exception) { }
            }
        }

        // 3) Theo dõi liên tục khi app mở
        for (p in ps.filter { it != LocationManager.PASSIVE_PROVIDER }) {
            try { lm.requestLocationUpdates(p, 2_000L, 0f, listener, Looper.getMainLooper()) } catch (_: Exception) { }
        }
    }

    fun stop() {
        running = false
        try { lm.removeUpdates(listener) } catch (_: Exception) { }
    }

    /** Bấm "Lấy lại GPS". */
    fun refresh() {
        lastGeocoded = null
        last?.let { geocode(it) }
        stop(); start()
    }

    private fun update(l: Location) {
        val cur = last
        // Bỏ qua vị trí cũ hơn / kém chính xác hơn nhiều so với vị trí đang có
        if (cur != null && l.time < cur.time - 60_000 && l.accuracy > cur.accuracy) return
        // Vị trí kém chính xác (sai số > 60 m, thường gặp trong nhà) không làm đổi vị trí đang dùng
        if (cur != null && l.hasAccuracy() && l.accuracy > 60f && cur.hasAccuracy() && cur.accuracy < l.accuracy) return
        last = l
        val prev = lastGeocoded
        // Chỉ tìm lại địa chỉ khi đã đi khỏi chỗ cũ rõ ràng (> 40 m và vượt quá sai số GPS) → địa chỉ không nhảy qua lại
        if (prev != null) {
            val moved = prev.distanceTo(l)
            val noise = if (l.hasAccuracy()) l.accuracy else 30f
            if (moved < 40f || moved < noise) return
        }
        lastGeocoded = l
        geocode(l)
    }

    private fun geocode(l: Location) {
        val seq = ++geoSeq
        geoExec.execute {
            val addr: String? = try { bestAddress(l) } catch (_: Exception) { null }
            main.post {
                if (seq != geoSeq) return@post   // đã có kết quả mới hơn
                if (addr != null) {
                    s.lastAddr = addr; s.lastLat = l.latitude.toFloat(); s.lastLon = l.longitude.toFloat()
                    onAddress(addr)
                } else {
                    // Mất mạng: dùng địa chỉ đã lưu nếu vẫn ở gần, không thì hiện tọa độ
                    val c = Location("cache").apply { latitude = s.lastLat.toDouble(); longitude = s.lastLon.toDouble() }
                    if (s.lastAddr.isNotEmpty() && s.lastLat != 0f && c.distanceTo(l) < 300f) onAddress(s.lastAddr)
                    else onAddress(String.format(Locale.US, "%.5f, %.5f", l.latitude, l.longitude))
                }
            }
        }
    }

    private val plusCode = Regex("\\b[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{0,3}\\b")

    /**
     * Lấy địa chỉ đầy đủ nhất có thể (có số nhà / ngõ / đường):
     * 1) Google: xin 5 kết quả, chọn kết quả đầu tiên có số nhà hoặc tên đường (không phải mã kiểu "XRJ2+2XW").
     * 2) Nếu Google không có: hỏi OpenStreetMap (cần mạng).
     * 3) Cuối cùng mới dùng kết quả Google chỉ có phường/xã.
     */
    private fun bestAddress(l: Location): String? {
        var fallback: String? = null
        if (Geocoder.isPresent()) {
            @Suppress("DEPRECATION")
            val list = try { Geocoder(ctx, Locale("vi", "VN")).getFromLocation(l.latitude, l.longitude, 5) } catch (_: Exception) { null }
            if (!list.isNullOrEmpty()) {
                val good = list.firstOrNull { a ->
                    val line = a.getAddressLine(0) ?: ""
                    val street = (a.subThoroughfare ?: a.thoroughfare ?: a.premises ?: "")
                    line.isNotBlank() && street.isNotBlank() && !plusCode.containsMatchIn(street) && !plusCode.matches(line.substringBefore(',').trim())
                }
                if (good != null) return clean(good.getAddressLine(0))
                fallback = list.firstOrNull()?.getAddressLine(0)?.let { clean(it) }
            }
        }
        return osm(l) ?: fallback
    }

    /** Địa chỉ từ OpenStreetMap (Nominatim) – chỉ dùng khi có số nhà hoặc tên đường/ngõ. */
    private fun osm(l: Location): String? = try {
        val url = java.net.URL(String.format(Locale.US,
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1&accept-language=vi",
            l.latitude, l.longitude))
        val con = (url.openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 6000; readTimeout = 6000
            setRequestProperty("User-Agent", "TimeMark-Android/1.0 (personal camera app)")
        }
        val body = con.inputStream.bufferedReader().use { it.readText() }
        con.disconnect()
        val a = org.json.JSONObject(body).optJSONObject("address")
        if (a == null) null else {
            fun g(vararg k: String) = k.firstNotNullOfOrNull { key -> a.optString(key).takeIf { it.isNotBlank() } }
            val house = g("house_number")
            val road = g("road", "pedestrian", "footway", "path")
            if (house == null && road == null) null
            else listOfNotNull(house, road, g("hamlet", "neighbourhood", "quarter"), g("suburb", "village"),
                g("city_district", "town", "county"), g("city", "state"))
                .distinct().joinToString(", ")
        }
    } catch (_: Exception) { null }

    private fun clean(s: String): String {
        var r = s.trim()
        // Bỏ mã vị trí Google (Plus Code) kiểu "XRJ2+2XW" khi chỗ đó không có số nhà
        r = r.replace(Regex("\\b[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{0,3}\\b,?\\s*"), "")
        r = r.replace(Regex(",?\\s*(Việt Nam|Vietnam|Viet Nam)\\s*$", RegexOption.IGNORE_CASE), "")
        r = r.replace(Regex(",?\\s*\\d{5,6}\\s*(?=,|$)"), "")
        return r.trim().trimEnd(',').trim()
    }
}

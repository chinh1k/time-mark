package com.chinh.cameragio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.concurrent.thread

/** Lấy vị trí GPS và đổi ra địa chỉ tiếng Việt. */
class LocationHelper(private val ctx: Context, private val onAddress: (String) -> Unit) {
    var last: Location? = null
        private set
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val main = Handler(Looper.getMainLooper())
    private var lastGeocoded: Location? = null
    private var running = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { update(location) }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    fun hasPermission() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission() || running) return
        running = true
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!lm.isProviderEnabled(p)) continue
                lm.getLastKnownLocation(p)?.let { l -> if (last == null || l.time > last!!.time) update(l) }
                lm.requestLocationUpdates(p, 20_000L, 10f, listener, Looper.getMainLooper())
            } catch (_: Exception) { }
        }
    }

    fun stop() {
        running = false
        try { lm.removeUpdates(listener) } catch (_: Exception) { }
    }

    /** Bấm "Lấy lại GPS": bỏ qua bộ nhớ đệm và đổi lại địa chỉ. */
    fun refresh() {
        lastGeocoded = null
        last?.let { geocode(it) }
        stop(); start()
    }

    private fun update(l: Location) {
        last = l
        val prev = lastGeocoded
        if (prev != null && prev.distanceTo(l) < 15f) return
        lastGeocoded = l
        geocode(l)
    }

    private fun geocode(l: Location) {
        thread {
            var addr: String? = null
            try {
                if (Geocoder.isPresent()) {
                    @Suppress("DEPRECATION")
                    val list = Geocoder(ctx, Locale("vi", "VN")).getFromLocation(l.latitude, l.longitude, 1)
                    addr = list?.firstOrNull()?.getAddressLine(0)?.let { clean(it) }
                }
            } catch (_: Exception) { }
            val result = addr ?: String.format(Locale.US, "%.5f, %.5f", l.latitude, l.longitude)
            main.post { onAddress(result) }
        }
    }

    private fun clean(s: String): String {
        var r = s.trim()
        r = r.replace(Regex(",?\\s*(Việt Nam|Vietnam|Viet Nam)\\s*$", RegexOption.IGNORE_CASE), "")
        r = r.replace(Regex(",?\\s*\\d{5,6}\\s*(?=,|$)"), "")
        return r.trim().trimEnd(',').trim()
    }
}

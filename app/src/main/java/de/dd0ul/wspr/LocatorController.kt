package de.dd0ul.wspr

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper

class LocatorController(context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var listener: LocationListener? = null
    private var timeout: Runnable? = null
    @SuppressLint("MissingPermission")
    fun request(result: (Result<Location>) -> Unit) {
        cancel()
        try {
            check(manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) { "Enable GPS in Android settings" }
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (listener !== this) return
                    cancel(); result(Result.success(location))
                }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) { cancel(); result(Result.failure(IllegalStateException("GPS disabled"))) }
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            listener = l
            timeout = Runnable { cancel(); result(Result.failure(IllegalStateException("GPS timeout; try outdoors"))) }.also { handler.postDelayed(it, 60000) }
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, l, Looper.getMainLooper())
        } catch (e: Exception) { cancel(); result(Result.failure(e)) }
    }
    fun cancel() { timeout?.let { handler.removeCallbacks(it) }; timeout = null; listener?.let { runCatching { manager.removeUpdates(it) } }; listener = null }
}

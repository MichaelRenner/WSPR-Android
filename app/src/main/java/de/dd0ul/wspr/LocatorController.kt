package de.dd0ul.wspr

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

class LocatorController(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var listener: LocationListener? = null
    private var timeout: Runnable? = null
    private var token: CancellationTokenSource? = null
    private var generation = 0

    companion object {
        fun ageSeconds(location: Location): Long =
            ((SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000_000L).coerceAtLeast(0)
    }

    @SuppressLint("MissingPermission")
    fun request(result: (Result<Location>) -> Unit) {
        cancel()
        val id = generation
        fun finish(value: Result<Location>) {
            if (id != generation) return
            cancel()
            result(value)
        }
        fun usable(location: Location?): Boolean = location != null && location.hasAccuracy() &&
            location.accuracy <= 1000f && ageSeconds(location) <= 120
        fun fallback() {
            if (id != generation) return
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (usable(location)) finish(Result.success(location))
                }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            listener = l
            var started = false
            for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
                runCatching {
                    if (manager.isProviderEnabled(provider)) {
                        manager.requestLocationUpdates(provider, 0L, 0f, l, Looper.getMainLooper())
                        started = true
                    }
                }
            }
            if (!started) finish(Result.failure(IllegalStateException("No location provider available; check Android settings")))
        }
        try {
            check(manager.isLocationEnabled) { "Enable location in Android settings" }
            val cached = manager.getProviders(true).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }.filter { usable(it) }.minByOrNull { it.accuracy }
            if (cached != null) { finish(Result.success(cached)); return }
            timeout = Runnable { finish(Result.failure(IllegalStateException("No sufficiently accurate location within 60 s; try manual entry"))) }.also { handler.postDelayed(it, 60_000) }
            if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) {
                fallback(); return
            }
            val source = CancellationTokenSource().also { token = it }
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setMaxUpdateAgeMillis(120_000L)
                .setDurationMillis(15_000L)
                .build()
            LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(request, source.token)
                .addOnCompleteListener(context.mainExecutor) { task ->
                    if (id == generation) {
                        val location = if (task.isSuccessful) task.result else null
                        if (location != null && usable(location)) finish(Result.success(location)) else fallback()
                    }
                }
        } catch (e: Exception) { finish(Result.failure(e)) }
    }

    fun cancel() {
        generation++
        timeout?.let { handler.removeCallbacks(it) }; timeout = null
        token?.cancel(); token = null
        listener?.let { runCatching { manager.removeUpdates(it) } }; listener = null
    }
}

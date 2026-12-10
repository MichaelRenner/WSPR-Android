package de.dd0ul.wspr

import android.content.Context
import androidx.compose.runtime.*

/** One selected CAT transport for UI, scheduler and reporting. */
internal class CatController(context: Context) {
    private val prefs = context.getSharedPreferences("network_cat", Context.MODE_PRIVATE)
    private val usb = UsbCat(context)
    private val net = NetworkCat()
    var network by mutableStateOf(prefs.getBoolean("network", false)); private set
    var host by mutableStateOf(prefs.getString("host", "solaris") ?: "solaris"); private set
    var port by mutableStateOf(prefs.getString("port", "4532") ?: "4532"); private set
    val radio get() = usb.radio
    val rxOnly get() = radio.rxOnly
    val rxDialFrequency get() = frequency?.takeIf { network || !radio.handheld || usb.handheldUsb }
    val handheldUsb get() = !network && radio.handheld
    val baud get() = usb.baud
    val active get() = if (network) net.active else usb.active
    val frequency get() = if (network) net.frequency else usb.frequency
    val status get() = if (network) net.status else usb.status
    val detail get() = if (network) net.detail else usb.detail
    val tuning get() = if (network) net.tuning else usb.tuning
    val tuneFailed get() = if (network) net.tuneFailed else usb.tuneFailed
    val releaseWarning get() = net.releaseWarning || usb.releaseWarning
    var pttEnabled: Boolean
        get() = !rxOnly && (if (network) net.pttEnabled else usb.pttEnabled)
        set(value) { if (network) net.pttEnabled = value && !rxOnly else usb.pttEnabled = value && !rxOnly }
    fun transport(value: Boolean) {
        stop(); usb.pttEnabled = false; net.pttEnabled = false; network = value
        prefs.edit().putBoolean("network", value).apply()
    }
    fun endpoint(host: String, port: String) {
        stop(); this.host = host.trim().take(253); this.port = port.filter(Char::isDigit).take(5)
        prefs.edit().putString("host", this.host).putString("port", this.port).apply()
    }
    fun select(radio: CatRadio, baud: Int) { stop(); net.pttEnabled = false; usb.select(radio, baud); if (radio.networkOnly && !network) transport(true) }
    fun connect() {
        if (network) {
            val number = port.toIntOrNull() ?: return
            if (number !in 1..65535 || host.isBlank()) return
            net.connect(host, number, rxOnly)
        } else if (!radio.networkOnly) usb.connect()
    }
    fun tune(dial: Dial) { if (network) net.tune(dial) else usb.tune(dial) }
    fun requestPtt(): Any { check(!rxOnly); return if (network) net.requestPtt() else usb.requestPtt() }
    fun releasePtt() { usb.releasePtt(); net.releasePtt() }
    fun isKeyed(token: Any) = if (network) net.isKeyed(token) else usb.isKeyed(token)
    fun stop() { usb.stop(); net.stop() }
    fun close() { usb.close(); net.close() }
}

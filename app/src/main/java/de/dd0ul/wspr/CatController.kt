package de.dd0ul.wspr

import android.content.Context
import androidx.compose.runtime.*

/** One selected CAT transport for UI, scheduler and reporting. */
internal class CatController(context: Context) {
    private val prefs = context.getSharedPreferences("network_cat", Context.MODE_PRIVATE)
    private val usb = UsbCat(context)
    private val net = NetworkCat()
    // Hamlib uses the existing live USB session, never a second serial connection.
    internal interface HamlibSession {
        val leadMs: Long
        val active: Boolean
        val ready: Boolean
        val releaseWarning: Boolean
        val offConfirmed: Boolean
        val frequency: Long?
        fun powerReady(dbm: Int): Boolean
        fun bandAllowsTx(audioHz: Int): Boolean
        fun preparePtt()
        fun requestPtt(): Any
        fun isKeyed(token: Any): Boolean
        fun releasePtt()
    }
    private var hamlibSession by mutableStateOf<HamlibSession?>(null)
    private var hamlibReleaseUnconfirmed by mutableStateOf(false)
    val hamlibTx get() = hamlibSession != null
    val hamlibLeadMs get() = hamlibSession?.leadMs ?: HamlibCatalog.DEFAULT_PTT_LEAD_MS
    fun prepareHamlibPtt() { hamlibSession?.preparePtt() }
    val hamlibTxReady get() = hamlibSession?.ready == true && !releaseWarning
    fun hamlibBandAllowsTx(audioHz: Int): Boolean = hamlibSession?.bandAllowsTx(audioHz) == true
    internal fun attachHamlib(session: HamlibSession?) {
        if (hamlibSession === session) return
        hamlibSession?.let {
            it.releasePtt()
            hamlibReleaseUnconfirmed = it.releaseWarning ||
                (hamlibReleaseUnconfirmed && !it.offConfirmed)
        }
        hamlibSession = session
    }
    internal fun detachHamlib(session: HamlibSession) {
        if (hamlibSession === session) attachHamlib(null)
    }

    var network by mutableStateOf(prefs.getBoolean("network", false)); private set
    // Preserve explicitly selected transports and legacy installations with saved station/USB settings.
    private val defaultNone = !prefs.getBoolean("network", false) &&
        !context.getSharedPreferences("station", Context.MODE_PRIVATE).contains("call") &&
        !context.getSharedPreferences("usb_cat", Context.MODE_PRIVATE).contains("radio")
    var none by mutableStateOf(prefs.getBoolean("none", defaultNone)); private set
    init {
        if (!prefs.contains("none")) prefs.edit().putBoolean("none", none).apply()
    }
    var powerSync by mutableStateOf(prefs.getBoolean("power_sync", false) && !none); private set
    val power get() = if (network) net.power else usb.power
    val powerSupported get() = !none && !rxOnly && (network || radio == CatRadio.FTX1 || radio == CatRadio.TS480)
    fun configurePowerSync(value: Boolean) {
        powerSync = value && powerSupported
        prefs.edit().putBoolean("power_sync", powerSync).apply()
        usb.power.reset(); net.power.reset()
    }
    fun refreshPower() {
        if (powerSync && powerSupported && active && !tuning && !releaseWarning)
            frequency?.let { power.request(it) }
    }
    fun setPower(dbm: Int) {
        if (powerSync && powerSupported && active && !tuning && !releaseWarning && power.reading?.dial == frequency)
            frequency?.let { power.request(it, dbm) }
    }
    fun powerReady(dbm: Int): Boolean = hamlibSession?.powerReady(dbm) ?: (!powerSync || (powerSupported && active && !tuning &&
        !power.busy && !power.failed && frequency != null &&
        power.reading?.let { it.dial == frequency && RfPower.bestMatch(it.milliwatts) == dbm } == true))
    var host by mutableStateOf(prefs.getString("host", "solaris") ?: "solaris"); private set
    var port by mutableStateOf(prefs.getString("port", "4532") ?: "4532"); private set
    val radio get() = usb.radio
    val rxOnly get() = if (hamlibTx) false else !none && radio.rxOnly
    val rxDialFrequency get() = frequency?.takeIf { network || !radio.handheld || usb.handheldUsb }
    val handheldUsb get() = !none && !network && radio.handheld
    val baud get() = usb.baud
    val active get() = hamlibSession?.active ?: (!none && (if (network) net.active else usb.active))
    val frequency get() = if (hamlibTx) hamlibSession?.frequency else if (none) null else if (network) net.frequency else usb.frequency
    val status get() = if (none) R.string.cat_none else if (network) net.status else usb.status
    val detail get() = if (network) net.detail else usb.detail
    val tuning get() = !none && (if (network) net.tuning else usb.tuning)
    val tuneFailed get() = !none && (if (network) net.tuneFailed else usb.tuneFailed)
    val releaseWarning get() = net.releaseWarning || usb.releaseWarning ||
        (hamlibSession?.releaseWarning == true) ||
        (hamlibReleaseUnconfirmed && hamlibSession?.offConfirmed != true)
    var pttEnabled: Boolean
        get() = hamlibTx || (!none && !rxOnly && (if (network) net.pttEnabled else usb.pttEnabled))
        set(value) { if (!none) { if (network) net.pttEnabled = value && !rxOnly else usb.pttEnabled = value && !rxOnly } }
    fun transport(mode: String) {
        require(mode in listOf("none", "usb", "network"))
        stop(); usb.pttEnabled = false; net.pttEnabled = false
        none = mode == "none"; network = mode == "network"
        prefs.edit().putBoolean("network", network).putBoolean("none", none).apply()
        if (!powerSupported) configurePowerSync(false)
    }
    fun endpoint(host: String, port: String) {
        stop(); this.host = host.trim().take(253); this.port = port.filter(Char::isDigit).take(5)
        prefs.edit().putString("host", this.host).putString("port", this.port).apply()
    }
    fun select(radio: CatRadio, baud: Int) { stop(); net.pttEnabled = false; usb.select(radio, baud); if (!powerSupported) configurePowerSync(false) }
    fun connect() {
        if (none) return
        if (network) {
            val number = port.toIntOrNull() ?: return
            if (number !in 1..65535 || host.isBlank()) return
            net.connect(host, number, rxOnly)
        } else usb.connect()
    }
    fun tune(dial: Dial) { if (!none) { power.reset(); if (network) net.tune(dial) else usb.tune(dial) } }
    fun requestPtt(): Any {
        hamlibSession?.let { return it.requestPtt() }
        check(!none && !rxOnly); return if (network) net.requestPtt() else usb.requestPtt()
    }
    fun releasePtt() {
        hamlibSession?.let { it.releasePtt(); return }
        usb.releasePtt(); net.releasePtt()
    }
    fun isKeyed(token: Any) = hamlibSession?.isKeyed(token) ?: (if (network) net.isKeyed(token) else usb.isKeyed(token))
    fun stop() { hamlibSession?.releasePtt(); usb.stop(); net.stop() }
    fun close() { hamlibSession?.releasePtt(); usb.close(); net.close() }
}

package de.dd0ul.wspr

internal object HamlibCatalog {
    data class FrequencyRange(val fromHz: Long, val toHz: Long, val modes: Int) {
        fun covers(from: Long, to: Long, mode: Int) =
            from >= fromHz && to <= toHz && from <= to && (modes and mode) != 0
    }
    const val USB = 1
    const val PKTUSB = 2
    data class Model(val id: Int, val manufacturer: String, val name: String,
        val rxRanges: List<FrequencyRange> = emptyList(), val txRanges: List<FrequencyRange> = emptyList(),
        val serial: Boolean = false, val catPtt: Boolean = false, val maxBaud: Int = 9600,
        val dataBits: Int = 8, val stopBits: Int = 1, val parity: Int = 0, val handshake: Int = 0)

    internal fun parseRanges(value: String): List<FrequencyRange> = value.split(';').mapNotNull { item ->
        val p = item.split(',')
        if (p.size != 3) return@mapNotNull null
        val from = p[0].toLongOrNull() ?: return@mapNotNull null
        val to = p[1].toLongOrNull() ?: return@mapNotNull null
        val modes = p[2].toIntOrNull() ?: return@mapNotNull null
        if (from < 0 || to < from || modes !in 1..3) null else FrequencyRange(from, to, modes)
    }
    fun tuneMode(model: Model, dial: Dial): Int? {
        if (!supportsTune(model)) return null
        // Hamlib omits Band B HF RX; also permit the two VHF/UHF WSPR bands.
        if (isThd74(model)) return if (dial.hz in 100000L..53998500L ||
            dial.hz in 144000000L..145998500L || dial.hz in 430000000L..439998500L) USB else null
        if (dial.hz !in 100000L..500000000L) return null
        val modes = when {
            isIcomUsb(model) || isX6100(model) -> listOf(PKTUSB, USB)
            else -> listOf(USB, PKTUSB)
        }
        return modes.firstOrNull { mode -> model.rxRanges.any { it.covers(dial.hz, dial.hz + 1500L, mode) } }
    }
    fun bands(model: Model): List<Dial> = Dial.manual.filter { tuneMode(model, it) != null }
    fun txAllowed(model: Model, dialHz: Long?, mode: Int, audioHz: Int): Boolean {
        if (!supportsPtt(model) || dialHz == null || dialHz !in 100000L..500000000L ||
            mode !in listOf(USB, PKTUSB) || audioHz !in 200..3000) return false
        // WSPR occupies four tones, about 6 Hz total including a margin.
        val start = dialHz + audioHz
        return model.rxRanges.any { it.covers(dialHz, start + 6, mode) } &&
            model.txRanges.any { it.covers(start, start + 6, mode) }
    }
    fun rxOnlySettings(model: Model?, dialHz: Long?, audioHz: Int): Boolean {
        if (model == null || !supportsPtt(model)) return true
        val dial = Dial.manual.firstOrNull { it.hz == dialHz } ?: return false
        val mode = tuneMode(model, dial) ?: return true
        return !txAllowed(model, dial.hz, mode, audioHz.takeIf { it in 200..3000 } ?: 1500)
    }
    fun bandLabel(model: Model, dial: Dial, audioHz: Int, rxOnlyLabel: String): String =
        dial.label + if (tuneMode(model, dial)?.let { txAllowed(model, dial.hz, it, audioHz) } == true)
            "" else " · $rxOnlyLabel"
    private external fun nativeRead(model: Int, endpoint: String, observer: java.util.function.Predicate<String>?, tune: java.util.function.LongSupplier?, tuneResult: java.util.function.Consumer<String>?): String
    @Synchronized fun readDummy(model: Model): String {
        require(model.id == 1) { "Only Dummy is enabled in this test stage" }
        check(models.isNotEmpty())
        return nativeRead(model.id, "", null, null, null)
    }
    fun isFtx(model: Model): Boolean = model.manufacturer.equals("Yaesu", true) &&
        model.name.replace("-", "").replace(" ", "").equals("FTX1", true)
    fun isThd74(model: Model): Boolean = model.manufacturer.equals("Kenwood", true) &&
        model.name.replace("-", "").replace(" ", "").equals("THD74", true)
    fun isX6100(model: Model): Boolean = model.id == 3087
    // Known USB port mappings are retained; all other serial rigs use the generic USB port picker.
    fun isIcomUsb(model: Model): Boolean = model.manufacturer.equals("Icom", true) && model.id in setOf(3073, 3078, 3085)
    fun isKnownYaesu(model: Model): Boolean = model.manufacturer.equals("Yaesu", true) && model.id in setOf(1035, 1049, 1051)
    fun genericUsb(model: Model): Boolean = model.serial && model.id != 1 && !isIcomUsb(model) && !isX6100(model) && !isKnownYaesu(model) && !isThd74(model)
    fun supportsUsbRead(model: Model): Boolean = model.id != 1 && (model.serial || isThd74(model))
    fun supportsTune(model: Model): Boolean = supportsUsbRead(model)
    const val DEFAULT_PTT_LEAD_MS = 200L
    val pttLeadOptions = listOf(100L, 200L, 300L, 500L, 750L, 1000L, 1500L, 2000L, 3000L, 4000L, 6000L)
    @Synchronized fun readUsb(model: Model, endpoint: String, observer: java.util.function.Predicate<String>? = null,
        tune: java.util.function.LongSupplier? = null, tuneResult: java.util.function.Consumer<String>? = null): String {
        require(supportsUsbRead(model))
        check(models.isNotEmpty())
        return nativeRead(model.id, endpoint, observer, tune, tuneResult)
    }
    // Reserved commands on the existing live-session LongSupplier.
    const val PTT_ON = -100001L
    const val PTT_OFF = -100002L
    const val PTT_READ = -100003L
    const val PTT_WAIT = -100004L
    fun supportsPtt(model: Model): Boolean = supportsUsbRead(model) && model.catPtt && model.txRanges.isNotEmpty()
    private external fun nativeModels(): ArrayList<String>
    var loadError: String? = null; private set
    val models: List<Model> by lazy {
        try {
            System.loadLibrary("hamlib")
            System.loadLibrary("hamlibcatalog")
            nativeModels().mapNotNull { row ->
                val p = row.split('\t', limit = 12)
                if (p.size != 12) null else p[0].toIntOrNull()?.let { Model(it, p[1], p[2], parseRanges(p[3]), parseRanges(p[4]),
                    p[5] == "1", p[6] == "1", p[7].toIntOrNull() ?: 9600, p[8].toIntOrNull() ?: 8,
                    p[9].toIntOrNull() ?: 1, p[10].toIntOrNull() ?: 0, p[11].toIntOrNull() ?: 0) }
            }.distinctBy { it.id }.sortedWith(compareBy<Model, String>(String.CASE_INSENSITIVE_ORDER) { it.manufacturer }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        } catch (e: LinkageError) { loadError = e.toString(); android.util.Log.e("HamlibCatalog", "Native load failed", e); emptyList() }
    }
}

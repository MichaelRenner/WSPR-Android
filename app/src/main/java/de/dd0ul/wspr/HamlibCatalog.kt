package de.dd0ul.wspr

internal object HamlibCatalog {
    data class Model(val id: Int, val manufacturer: String, val name: String)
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
    // Explicit USB beta profiles. A catalog entry alone does not establish USB or TX support.
    fun isIcomUsb(model: Model): Boolean = model.manufacturer.equals("Icom", true) && model.id in setOf(3073, 3078, 3085)
    fun supportsUsbRead(model: Model): Boolean = supportsPtt(model) || isThd74(model)
    fun supportsTune(model: Model): Boolean = supportsUsbRead(model)
    fun txLeadMs(model: Model): Long = if (model.id == 1051) 3000L else 6000L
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
    fun supportsPtt(model: Model): Boolean = isIcomUsb(model) || isX6100(model) ||
        (model.manufacturer.equals("Yaesu", true) && model.id in setOf(1035, 1049, 1051))
    private external fun nativeModels(): ArrayList<String>
    var loadError: String? = null; private set
    val models: List<Model> by lazy {
        try {
            System.loadLibrary("hamlib")
            System.loadLibrary("hamlibcatalog")
            nativeModels().mapNotNull { row ->
                val p = row.split('\t', limit = 3)
                if (p.size != 3) null else p[0].toIntOrNull()?.let { Model(it, p[1], p[2]) }
            }.distinctBy { it.id }.sortedWith(compareBy<Model, String>(String.CASE_INSENSITIVE_ORDER) { it.manufacturer }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        } catch (e: LinkageError) { loadError = e.toString(); android.util.Log.e("HamlibCatalog", "Native load failed", e); emptyList() }
    }
}

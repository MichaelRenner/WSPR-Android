package de.dd0ul.wspr

internal object HamlibCatalog {
    data class Model(val id: Int, val manufacturer: String, val name: String)
    private external fun nativeRead(model: Int, endpoint: String): String
    @Synchronized fun readDummy(model: Model): String {
        require(model.id == 1) { "Only Dummy is enabled in this test stage" }
        check(models.isNotEmpty())
        return nativeRead(model.id, "")
    }
    private external fun nativeModels(): ArrayList<String>
    val models: List<Model> by lazy {
        try {
            System.loadLibrary("hamlib")
            System.loadLibrary("hamlibcatalog")
            nativeModels().mapNotNull { row ->
                val p = row.split('\t', limit = 3)
                if (p.size != 3) null else p[0].toIntOrNull()?.let { Model(it, p[1], p[2]) }
            }.distinctBy { it.id }.sortedWith(compareBy<Model, String>(String.CASE_INSENSITIVE_ORDER) { it.manufacturer }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        } catch (_: LinkageError) { emptyList() }
    }
}

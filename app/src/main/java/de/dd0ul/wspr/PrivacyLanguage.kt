package de.dd0ul.wspr

internal object PrivacyLanguage {
    private const val ASSET = "file:///android_asset/privacy.html"
    fun url(language: String): String = ASSET + "#" + language.takeIf { it in listOf("de", "en", "fr") }.orEmpty().ifEmpty { "en" }
    fun allowed(candidate: String): Boolean = listOf("de", "en", "fr").any { candidate == url(it) } || candidate == ASSET
}

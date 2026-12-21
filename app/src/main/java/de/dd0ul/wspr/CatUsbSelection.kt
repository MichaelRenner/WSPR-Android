package de.dd0ul.wspr

/** Restore an explicitly chosen CAT port; never replace it with Auto if it is missing. */
internal object CatUsbSelection {
    data class Choice(val key: String, val label: String, val identity: String)
    data class Saved(val key: String, val identity: String)

    fun resolve(saved: Saved?, available: List<Choice>): Choice? {
        // null means explicit Auto; the USB backend handles the exactly-one-port check.
        if (saved == null) return null
        available.singleOrNull { it.key == saved.key && it.identity == saved.identity }?.let { return it }
        // Android's USB bus address can change on reconnect. Only substitute a unique
        // descriptor/port match; never guess among identical disconnected devices.
        return available.singleOrNull { it.identity == saved.identity }
    }
}

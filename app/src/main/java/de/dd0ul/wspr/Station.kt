package de.dd0ul.wspr

import java.util.Locale

fun formatGrid(value: String): String = value.mapIndexed { i, c ->
    when (i) { 0, 1 -> c.uppercaseChar(); 4, 5 -> c.lowercaseChar(); else -> c }
}.joinToString("")

enum class MessageType(val label: String) { TYPE1("Type 1 — Standard"), TYPE2("Type 2 — Compound"), TYPE3("Type 3 — Extended grid"), AUTO("Auto — Alternate") }

data class Station(val call: String = "", val grid: String = "", val power: Int = 30, val type: MessageType = MessageType.TYPE1, val frequency: String = "1500", val level: Int = 50, val repeat: Boolean = false, val output: String = "", val input: String = "", val txProbability: Int = 20, val autoRatio: Int = 3) {
    companion object { val powers = (0..60).filter { it % 10 in listOf(0, 3, 7) } }
    private val standard = Regex("[A-Z0-9]?[A-Z][0-9][A-Z]{1,3}|[A-Z0-9]{2}[0-9][A-Z]{1,3}")
    private val compound = Regex("[A-Z0-9]{1,6}/[A-Z0-9]{1,6}")
    private val grid4 = Regex("[A-R]{2}[0-9]{2}")
    private val grid6 = Regex("[A-R]{2}[0-9]{2}[A-X]{2}")
    fun errors(): List<String> = buildList {
        val c = call.trim().uppercase(Locale.ROOT)
        val g = grid.uppercase(Locale.ROOT)
        val isStandard = standard.matches(c)
        val isCompound = compound.matches(c) && c.split('/').let { (a,b) -> (standard.matches(a) && (b.length == 1 || (b.length == 2 && b.all(Char::isDigit) && b.toInt() >= 10))) || (standard.matches(b) && a.length <= 3) }
        if (!(when(type) { MessageType.TYPE1 -> isStandard; MessageType.TYPE2 -> isCompound; else -> isStandard || isCompound })) add("Check callsign (preliminary format check)")
        if (type == MessageType.TYPE1 && !grid4.matches(g.take(4))) add("Enter a four-character grid")
        if (type in listOf(MessageType.TYPE3, MessageType.AUTO) && !grid6.matches(g)) add("Enter a six-character grid")
        if (c.length > 12) add("Callsign must be at most 12 characters")
        if (power !in powers) add("Invalid WSPR power")
        if ((frequency.toIntOrNull() ?: 0) !in 200..3000) add("Audio frequency must be 200–3000 Hz")
    }
    fun messages(): List<String> {
        if (errors().isNotEmpty()) return emptyList()
        val c = call.trim().uppercase(Locale.ROOT); val g = formatGrid(grid)
        val first = if ('/' in c) "$c $power" else "$c ${g.take(4)} $power"
        val third = "<$c> $g $power"
        return when(type) { MessageType.TYPE1, MessageType.TYPE2 -> listOf(first); MessageType.TYPE3 -> listOf(third); MessageType.AUTO -> List(autoRatio.coerceIn(1, 4)) { first } + third }
    }
}

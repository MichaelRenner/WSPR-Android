package de.dd0ul.wspr
import android.content.Context
class StationStore(context: Context) {
    private val p = context.getSharedPreferences("station", Context.MODE_PRIVATE)
    fun load() = Station(p.getString("call", "")?.trim() ?: "", formatGrid(p.getString("grid", "") ?: ""), p.getInt("power",30), runCatching { MessageType.valueOf(p.getString("type", "TYPE1")!!) }.getOrDefault(MessageType.TYPE1), p.getString("frequency", "1500") ?: "1500", p.getInt("level",50), p.getBoolean("repeat",false), p.getString("output", "") ?: "", p.getString("input", "") ?: "", p.getInt("txProbability",20).coerceIn(1,100), p.getInt("autoRatio",3).coerceIn(1,4))
    fun save(s: Station) { p.edit().putString("call",s.call.trim()).putString("grid",formatGrid(s.grid)).putInt("power",s.power).putString("type",s.type.name).putString("frequency",s.frequency).putInt("level",s.level).putBoolean("repeat",s.repeat).putString("output",s.output).putString("input",s.input).putInt("txProbability",s.txProbability).putInt("autoRatio",s.autoRatio).apply() }
}

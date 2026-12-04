package de.dd0ul.wspr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.pow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = StationStore(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF69D3BC))) { Screen(store) } }
    }
}

@Composable private fun Screen(store: StationStore) {
    var s by remember { mutableStateOf(store.load()) }
    fun update(next: Station) { s = next; store.save(next) }
    var tab by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while(true) { now = Instant.now(); delay(200) } }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC) }
    val next = Instant.ofEpochSecond((now.epochSecond / 120 + 1) * 120 + 1)
    Scaffold(bottomBar = { NavigationBar { listOf("TX", "RX", "Settings").forEachIndexed { i, label -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(listOf("TX","RX","⚙")[i]) }, label = { Text(label) }) } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("WSPR for Android", style = MaterialTheme.typography.headlineSmall)
            Text("v0.0.1 · UI prototype", style = MaterialTheme.typography.labelMedium)
            Text(fmt.format(now), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text("Next TX: ${fmt.format(next)} · ${next.epochSecond - now.epochSecond}s")
            HorizontalDivider()
            when(tab) {
                0 -> {
                    Text("Message type")
                    Choice(s.type.label, MessageType.entries.map { it.label }) { label -> update(s.copy(type = MessageType.entries.first { it.label == label })) }
                    OutlinedTextField(s.call, { update(s.copy(call = it.uppercase(Locale.ROOT).take(16))) }, label = { Text("Callsign") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (s.type != MessageType.TYPE2) OutlinedTextField(if (s.type == MessageType.TYPE1) s.grid.take(4) else s.grid, { v -> val g = v.uppercase(Locale.ROOT); update(s.copy(grid = if (s.type == MessageType.TYPE1 && g.length == 4 && g == s.grid.take(4)) s.grid else g.take(if(s.type == MessageType.TYPE1) 4 else 6))) }, label = { Text(if(s.type == MessageType.TYPE1) "Grid locator (4 characters)" else "Grid locator (6 characters)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("RF transmit power")
                    val powerLabels = Station.powers.map { p -> "$p dBm · ${String.format(Locale.US, "%.3g", 10.0.pow(if(p<30) p/10.0 else (p-30)/10.0))} ${if(p<30) "mW" else "W"}" }
                    Choice(powerLabels.getOrElse(Station.powers.indexOf(s.power)) { "Invalid power" }, powerLabels) { update(s.copy(power = Station.powers[powerLabels.indexOf(it)])) }
                    OutlinedTextField(s.frequency, { update(s.copy(frequency = it.filter(Char::isDigit).take(4))) }, label = { Text("Lowest audio tone (Hz)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Audio level: ${s.level}%")
                    Slider(s.level.toFloat(), { update(s.copy(level = it.toInt())) }, valueRange = 0f..100f)
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(s.repeat, { update(s.copy(repeat = it)) }); Spacer(Modifier.width(10.dp)); Text("Repeat transmissions") }
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Message preview"); s.messages().forEach { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }; s.errors().forEach { Text(it, color = MaterialTheme.colorScheme.error) } } }
                    if(s.type == MessageType.TYPE3) Text("Receiver must already know the callsign hash.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = {}, enabled = false) { Text("START TX") }; OutlinedButton(onClick = {}, enabled = false) { Text("STOP") }; OutlinedButton(onClick = {}, enabled = false) { Text("Test tone") } }
                    Text("Audio and encoder not implemented. No transmission possible.")
                }
                1 -> { Text("Receiver", style = MaterialTheme.typography.titleLarge); Text("Audio capture, waterfall and decoder are planned. No simulated reports.") }
                2 -> { Text("Audio interfaces", style = MaterialTheme.typography.titleLarge); Text("Input/output selection is planned for v0.0.2. No audio is currently routed."); Text("Station settings are saved automatically on this device."); Text("No network access, CAT, PTT or WSPRnet upload.") }
            }
        }
    }
}
@Composable private fun Choice(selected: String, choices: List<String>, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(selected + "  ▾") }; DropdownMenu(expanded = open, onDismissRequest = { open = false }) { choices.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { open = false; onChoose(option) }) } } }
}

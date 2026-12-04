package de.dd0ul.wspr

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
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
    private lateinit var audio: AudioController
    private lateinit var locator: LocatorController
    override fun onPause() { audio.stop(); locator.cancel(); super.onPause() }
    override fun onDestroy() { audio.close(); super.onDestroy() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val store = StationStore(this)
        audio = AudioController(this)
        locator = LocatorController(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF69D3BC))) { Screen(store, audio, locator) } }
    }
}

@Composable private fun Screen(store: StationStore, audio: AudioController, locator: LocatorController) {
    var s by remember { mutableStateOf(store.load()) }
    fun update(next: Station) { if (next.copy(level = s.level) != s) audio.stop(); if (next.level != s.level) audio.setLevel(next.level); s = next; store.save(next) }
    val context = LocalContext.current
    var gpsStatus by remember { mutableStateOf("") }
    fun getLocator() {
        gpsStatus = "Waiting for GPS fix…"
        locator.request { result -> result.fold(onSuccess = { location ->
            val grid = Maidenhead.locator(location.latitude, location.longitude)
            update(s.copy(grid = grid))
            gpsStatus = String.format(Locale.US, "%s · %.5f, %.5f · accuracy %.0f m", grid, location.latitude, location.longitude, location.accuracy)
        }, onFailure = { gpsStatus = it.message ?: "GPS failed" }) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) getLocator() else gpsStatus = "Precise location permission required; manual entry remains available"
    }
    var tab by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while(true) { now = Instant.now(); delay(200) } }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC) }
    val next = Instant.ofEpochMilli(WsprAudio.nextSlot(now.toEpochMilli()))
    Scaffold(bottomBar = { NavigationBar { listOf("TX", "RX", "Settings").forEachIndexed { i, label -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(listOf("TX","RX","⚙")[i]) }, label = { Text(label) }) } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("WSPR for Android", style = MaterialTheme.typography.headlineSmall)
            Text("v0.0.4 · Timed WSPR TX", style = MaterialTheme.typography.labelMedium)
            Text(fmt.format(now), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text("Next TX: ${fmt.format(next)} · ${next.epochSecond - now.epochSecond}s")
            HorizontalDivider()
            when(tab) {
                0 -> {
                    Text("Message type")
                    Choice(s.type.label, MessageType.entries.map { it.label }) { label -> update(s.copy(type = MessageType.entries.first { it.label == label })) }
                    OutlinedTextField(s.call, { update(s.copy(call = it.uppercase(Locale.ROOT).take(16))) }, label = { Text("Callsign") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (s.type != MessageType.TYPE2) OutlinedTextField(if (s.type == MessageType.TYPE1) s.grid.take(4) else s.grid, { v -> val g = v.uppercase(Locale.ROOT); update(s.copy(grid = if (s.type == MessageType.TYPE1 && g.length == 4 && g == s.grid.take(4)) s.grid else g.take(if(s.type == MessageType.TYPE1) 4 else 6))) }, label = { Text(if(s.type == MessageType.TYPE1) "Grid locator (4 characters)" else "Grid locator (6 characters)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (s.type != MessageType.TYPE2) {
                        OutlinedButton(onClick = {
                            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) getLocator()
                            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }, enabled = !audio.active) { Text("Get Locator from GPS") }
                        if (gpsStatus.isNotEmpty()) Text(gpsStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("RF transmit power")
                    val powerLabels = Station.powers.map { p -> "$p dBm · ${String.format(Locale.US, "%.3g", 10.0.pow(if(p<30) p/10.0 else (p-30)/10.0))} ${if(p<30) "mW" else "W"}" }
                    Choice(powerLabels.getOrElse(Station.powers.indexOf(s.power)) { "Invalid power" }, powerLabels) { update(s.copy(power = Station.powers[powerLabels.indexOf(it)])) }
                    OutlinedTextField(s.frequency, { update(s.copy(frequency = it.filter(Char::isDigit).take(4))) }, label = { Text("Lowest audio tone (Hz)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Audio level: ${s.level}%")
                    Slider(s.level.toFloat(), { update(s.copy(level = it.toInt())) }, valueRange = 0f..100f)
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(false, {}, enabled = false); Spacer(Modifier.width(10.dp)); Text("Repeat transmissions (planned)") }
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Message preview"); s.messages().forEach { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }; s.errors().forEach { Text(it, color = MaterialTheme.colorScheme.error) } } }
                    val encoded = remember(s) { s.messages().map { message -> runCatching { WsprEncoder.encode(message).joinToString("") } } }
                    if (encoded.isNotEmpty()) {
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("Encoded symbols (162 per message)")
                            encoded.forEach { result -> result.fold(onSuccess = { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) }, onFailure = { Text("Encoding failed: ${it.message}", color = MaterialTheme.colorScheme.error) }) }
                            Text("4-FSK · 1.46484375 Hz spacing · 110.592 s")
                        } }
                    }
                    if(s.type == MessageType.TYPE3) Text("Receiver must already know the callsign hash.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { audio.arm(s) }, enabled = !audio.active && s.errors().isEmpty() && encoded.isNotEmpty() && encoded.all { it.isSuccess }) { Text("START TX") }; OutlinedButton(onClick = { audio.stop() }, enabled = audio.active) { Text("STOP") }; OutlinedButton(onClick = { audio.start(s.frequency.toIntOrNull() ?: 0, s.level, s.output) }, enabled = !audio.active && (s.frequency.toIntOrNull() ?: 0) in 200..3000) { Text("Test tone") } }
                    Text(audio.status)
                    if (audio.active) LinearProgressIndicator(progress = { audio.progress }, modifier = Modifier.fillMaxWidth())
                    Text("Single TX at even UTC minute + 1 s. Auto sends first message only in this version. Keep app in foreground. No CAT/PTT.")
                }
                1 -> { Text("Receiver", style = MaterialTheme.typography.titleLarge); Text("Audio capture, waterfall and decoder are planned. No simulated reports.") }
                2 -> { Text("Audio interfaces", style = MaterialTheme.typography.titleLarge); Text("Output (TX)"); DeviceChoice(s.output, audio.outputs, audio) { update(s.copy(output = it)) }; Text("Input (RX, saved only)"); DeviceChoice(s.input, audio.inputs, audio) { update(s.copy(input = it)) }; Text(audio.status); Text("Input capture will be implemented later."); Text("Station settings are saved automatically on this device."); Text("No network access, CAT, PTT or WSPRnet upload.") }
            }
        }
    }
}
@Composable private fun Choice(selected: String, choices: List<String>, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(selected + "  ▾") }; DropdownMenu(expanded = open, onDismissRequest = { open = false }) { choices.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { open = false; onChoose(option) }) } } }
}

@Composable private fun DeviceChoice(selected: String, devices: List<android.media.AudioDeviceInfo>, audio: AudioController, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(audio.selectedLabel(selected, devices) + "  ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Android default") }, onClick = { open = false; onChoose("") })
            devices.forEach { device -> DropdownMenuItem(text = { Text(audio.label(device)) }, enabled = devices.count { audio.key(it) == audio.key(device) } == 1, onClick = { open = false; onChoose(audio.key(device)) }) }
        }
    }
}

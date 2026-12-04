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
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    private lateinit var rx: RxController
    private lateinit var locator: LocatorController
    override fun onPause() { audio.stop(); rx.stop(); locator.cancel(); super.onPause() }
    override fun onDestroy() { rx.close(); audio.close(); super.onDestroy() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val store = StationStore(this)
        audio = AudioController(this)
        rx = RxController(this)
        locator = LocatorController(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF69D3BC))) { Screen(store, audio, locator, rx) } }
    }
}

@Composable private fun Screen(store: StationStore, audio: AudioController, locator: LocatorController, rx: RxController) {
    var s by remember { mutableStateOf(store.load()) }
    fun update(next: Station) { if (next.copy(level = s.level) != s) { audio.stop(); rx.stop() }; if (next.level != s.level) audio.setLevel(next.level); s = next; store.save(next) }
    val context = LocalContext.current
    var gpsStatus by remember { mutableStateOf("") }
    fun getLocator() {
        gpsStatus = "Acquiring location…"
        locator.request { result -> result.fold(onSuccess = { location ->
            val grid = Maidenhead.locator(location.latitude, location.longitude)
            update(s.copy(grid = grid))
            gpsStatus = String.format(Locale.US, "%s · %.5f, %.5f · accuracy %.0f m · age %d s", grid, location.latitude, location.longitude, location.accuracy, LocatorController.ageSeconds(location))
        }, onFailure = { gpsStatus = it.message ?: "Location failed" }) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) getLocator() else gpsStatus = "Location permission required; manual entry remains available"
    }
    val rxPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) rx.start(s.input, s.frequency.toIntOrNull() ?: 1500, audio) else rx.stop("Microphone permission denied")
    }
    var tab by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while(true) { now = Instant.now(); delay(200) } }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC) }
    val next = Instant.ofEpochMilli(audio.nextTxSlot ?: WsprAudio.nextSlot(now.toEpochMilli()))
                    val encoded = remember(s) { s.messages().map { message -> runCatching { WsprEncoder.encode(message).joinToString("") } } }
    Scaffold(bottomBar = { Column {
        if (tab == 0) { Surface(tonalElevation = 3.dp) { Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(modifier = Modifier.weight(1f), onClick = { rx.stop(); audio.arm(s) }, enabled = !audio.active && s.errors().isEmpty() && encoded.isNotEmpty() && encoded.all { it.isSuccess }) { Text("START TX") }; OutlinedButton(modifier = Modifier.weight(1f), onClick = { audio.stop() }, enabled = audio.active) { Text("STOP") } }; OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { rx.stop(); audio.start(s.frequency.toIntOrNull() ?: 0, s.level, s.output) }, enabled = !audio.active && (s.frequency.toIntOrNull() ?: 0) in 200..3000) { Text("Test tone") }
                    Text(audio.status)
                    Text("Completed: ${audio.completed} · Skipped: ${audio.skipped}")
                    if (audio.active) LinearProgressIndicator(progress = { audio.progress }, modifier = Modifier.fillMaxWidth())
        } } }
        NavigationBar { listOf("TX", "RX", "Settings").forEachIndexed { i, label -> NavigationBarItem(selected = tab == i, onClick = { if (tab != i) { rx.stop(); audio.stop(); tab = i } }, icon = { Text(listOf("TX","RX","⚙")[i]) }, label = { Text(label) }) } } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("WSPR for Android", style = MaterialTheme.typography.headlineSmall)
            Text("v0.0.6 · WSPR TX / RX monitor", style = MaterialTheme.typography.labelMedium)
            Text(fmt.format(now), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text("Next TX: ${fmt.format(next)} · ${next.epochSecond - now.epochSecond}s")
            HorizontalDivider()
            when(tab) {
                0 -> {
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(s.repeat, { update(s.copy(repeat = it)) }, enabled = !audio.active); Spacer(Modifier.width(10.dp)); Text("Repeat transmissions") }
                    run {
                        Text("TX probability: ${s.txProbability}% per UTC slot")
                        Slider(s.txProbability.toFloat(), { update(s.copy(txProbability = it.toInt().coerceIn(1,100))) }, valueRange = 1f..100f, enabled = s.repeat && !audio.active)
                    }
                    Text("Message type")
                    Choice(s.type.label, MessageType.entries.map { it.label }) { label -> update(s.copy(type = MessageType.entries.first { it.label == label })) }
                    OutlinedTextField(s.call, { update(s.copy(call = it.uppercase(Locale.ROOT).take(16))) }, label = { Text("Callsign") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (s.type != MessageType.TYPE2) {
                        OutlinedTextField(
                            value = if (s.type == MessageType.TYPE1) s.grid.take(4) else s.grid,
                            onValueChange = { v ->
                                val g = formatGrid(v).take(if (s.type == MessageType.TYPE1) 4 else 6)
                                update(s.copy(grid = if (s.type == MessageType.TYPE1 && g == s.grid.take(4)) s.grid else g))
                            },
                            label = { Text(if (s.type == MessageType.TYPE1) "Grid locator (4 characters)" else "Grid locator (6 characters)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                IconButton(onClick = {
                                    if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) getLocator()
                                    else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }, enabled = !audio.active, modifier = Modifier.semantics { contentDescription = "Get locator from location services" }) {
                                    val tint = if (audio.active) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else MaterialTheme.colorScheme.primary
                                    Canvas(Modifier.size(24.dp)) {
                                        val r = size.minDimension / 2f
                                        val w = 2.dp.toPx()
                                        drawCircle(tint, radius = r * 0.63f, style = Stroke(w))
                                        drawCircle(tint, radius = r * 0.16f)
                                        for (d in listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f))) {
                                            drawLine(tint, center + d * (r * 0.65f), center + d * (r * 0.95f), strokeWidth = w)
                                        }
                                    }
                                }
                            }
                        )
                        if (gpsStatus.isNotEmpty()) Text(gpsStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("RF transmit power")
                    val powerLabels = Station.powers.map { p -> "$p dBm · ${String.format(Locale.US, "%.3g", 10.0.pow(if(p<30) p/10.0 else (p-30)/10.0))} ${if(p<30) "mW" else "W"}" }
                    Choice(powerLabels.getOrElse(Station.powers.indexOf(s.power)) { "Invalid power" }, powerLabels) { update(s.copy(power = Station.powers[powerLabels.indexOf(it)])) }
                    OutlinedTextField(s.frequency, { update(s.copy(frequency = it.filter(Char::isDigit).take(4))) }, label = { Text("Lowest audio tone (Hz)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Audio level: ${s.level}%")
                    Slider(s.level.toFloat(), { update(s.copy(level = it.toInt())) }, valueRange = 0f..100f)
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Message preview"); s.messages().forEach { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }; s.errors().forEach { Text(it, color = MaterialTheme.colorScheme.error) } } }
                    if (encoded.isNotEmpty()) {
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("Encoded symbols (162 per message)")
                            encoded.forEach { result -> result.fold(onSuccess = { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) }, onFailure = { Text("Encoding failed: ${it.message}", color = MaterialTheme.colorScheme.error) }) }
                            Text("4-FSK · 1.46484375 Hz spacing · 110.592 s")
                        } }
                    }
                    if(s.type == MessageType.TYPE3) Text("Receiver must already know the callsign hash.")
                    Text("TX at even UTC minute + 1 s. Auto alternates after completed transmissions in repeat mode. Single TX sends the first message. Keep app in foreground. No CAT/PTT.")
                }
                1 -> {
                    Text("Receiver", style = MaterialTheme.typography.titleLarge)
                    Text("Input: ${audio.selectedLabel(s.input, audio.inputs)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) rx.start(s.input, s.frequency.toIntOrNull() ?: 1500, audio)
                            else rxPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }, enabled = !rx.active, modifier = Modifier.weight(1f)) { Text("START RX") }
                        OutlinedButton(onClick = { rx.stop() }, enabled = rx.active, modifier = Modifier.weight(1f)) { Text("STOP RX") }
                    }
                    Text(rx.status + if (rx.route.isNotEmpty()) " · ${rx.route}" else "")
                    Text(String.format(Locale.US, "Input RMS: %.1f dBFS", rx.level))
                    LinearProgressIndicator(progress = { ((rx.level + 80f) / 80f).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth())
                    Waterfall(rx.rows, if (rx.rows.isEmpty()) s.frequency.toIntOrNull()?.coerceIn(200,3000) ?: 1500 else rx.center)
                    Text("48 kHz · FFT 32768 · 1.465 Hz/bin · newest row at top")
                    Text("Decoder planned for v0.0.7. No reports or uploads.")
                }
                2 -> { Text("Audio interfaces", style = MaterialTheme.typography.titleLarge); Text("Output (TX)"); DeviceChoice(s.output, audio.outputs, audio) { update(s.copy(output = it)) }; Text("Input (RX)"); DeviceChoice(s.input, audio.inputs, audio) { update(s.copy(input = it)) }; Text(audio.status);  Text("Station settings are saved automatically on this device."); Text("No CAT, PTT or WSPRnet upload.") }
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

@Composable private fun Waterfall(rows: List<FloatArray>, center: Int) {
    Canvas(Modifier.fillMaxWidth().height(260.dp)) {
        drawRect(Color(0xFF071525))
        val h = size.height / 120f
        rows.asReversed().forEachIndexed { y, row ->
            val w = size.width / row.size
            row.forEachIndexed { x, db ->
                val t = ((db + 100f) / 80f).coerceIn(0f, 1f)
                val color = when {
                    t < 0.5f -> Color(0f, t * 1.4f, 0.12f + t * 1.6f)
                    else -> Color((t - 0.5f) * 2f, 0.7f + (t - 0.5f) * 0.6f, (1f - t) * 1.8f)
                }
                drawRect(color, topLeft = Offset(x * w, y * h), size = androidx.compose.ui.geometry.Size(w + 0.5f, h + 0.5f))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${center - 100} Hz"); Text("$center Hz"); Text("${center + 100} Hz")
    }
}

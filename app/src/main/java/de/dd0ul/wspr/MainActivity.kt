package de.dd0ul.wspr

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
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
    private lateinit var cat: CatController
    private lateinit var reports: TxReports
    private var demo = false
    private var demoSpeaker: DemoSpeaker? = null
    private lateinit var uploader: RxUploader
    private var foreground by mutableStateOf(false)
    override fun onResume() { super.onResume(); foreground = true }
    override fun onStop() { if (!demo) cat.stop(); super.onStop() }
    override fun onPause() { foreground = false; demoSpeaker?.stop(); if (!demo) { audio.stop(); rx.stop(); locator.cancel() }; super.onPause() }
    override fun onDestroy() { demoSpeaker?.stop(); if (!demo) { uploader.close(); reports.close(); rx.close(); audio.close(); cat.close() }; super.onDestroy() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val modePrefs = getSharedPreferences("wspr_mode", Context.MODE_PRIVATE)
        val newInstall = !getSharedPreferences("station", Context.MODE_PRIVATE).contains("call")
        demo = modePrefs.getBoolean("demo", newInstall)
        val splashPrefs = getSharedPreferences("wspr_splash", Context.MODE_PRIVATE)
        val showSplash = savedInstanceState == null && !intent.getBooleanExtra("skip_splash_recreate", false) && (!splashPrefs.getBoolean("seen", false) || splashPrefs.getBoolean("enabled", false))
        fun changeMode(value: Boolean) {
            intent.putExtra("skip_splash_recreate", true)
            modePrefs.edit().putBoolean("demo", value).apply()
            recreate()
        }
        if (demo) {
            val speaker = DemoSpeaker(this)
            demoSpeaker = speaker
            setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF69D3BC))) {
                StartupSplash(showSplash) { DemoScreen(foreground, speaker, onLive = { changeMode(false) }) }
            } }
            return
        }
        val store = StationStore(this)
        reports = TxReports()
        cat = CatController(this)
        uploader = RxUploader(this)
        rx = RxController(this).apply { onDecoded = uploader::enqueue }
        audio = AudioController(this, cat, rx::suspendForPlayback, reports::completed)
        locator = LocatorController(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF69D3BC))) { StartupSplash(showSplash) { Screen(store, audio, locator, rx, cat, foreground, reports, uploader) { changeMode(true) } } } }
    }
}

private data class HamlibLiveRequest(val model: HamlibCatalog.Model, val baud: Int, val dtr: Boolean, val rts: Boolean, val timeout: Int, val usbDeviceName: String? = null, val pttLeadMs: Long = HamlibCatalog.DEFAULT_PTT_LEAD_MS, val usbPortIdentity: String? = null)

@Composable private fun Screen(store: StationStore, audio: AudioController, locator: LocatorController, rx: RxController, cat: CatController, foreground: Boolean, reports: TxReports, uploader: RxUploader, onDemo: () -> Unit) {
    var s by remember { mutableStateOf(store.load()) }
    fun update(next: Station) { if (next.copy(level = s.level) != s) { audio.stop() }; if (next.input != s.input || next.frequency != s.frequency) rx.stop(); if (next.level != s.level) audio.setLevel(next.level); s = next; store.save(next) }
    val context = LocalContext.current
    val systemLanguage = LocalConfiguration.current.locales[0]?.language ?: "en"
    val languagePrefs = remember(context) { context.getSharedPreferences("wspr_ui", Context.MODE_PRIVATE) }
    var hamlibMode by remember { mutableStateOf(false) }
    var selectedHamlibModel by remember { mutableStateOf<HamlibCatalog.Model?>(null) }
    var catManuallyDisconnected by rememberSaveable { mutableStateOf(false) }
    // Confirm the physical VFO at each new app session; keep the selection on rotation.
    var manualDialHz by rememberSaveable { mutableStateOf<Long?>(null) }
    var hamlibReading by remember { mutableStateOf(false) }
    var hamlibPolling by remember { mutableStateOf(false) }
    var hamlibLive by remember { mutableStateOf<HamlibLiveRequest?>(null) }
    val hamlibResult = remember { kotlinx.coroutines.flow.MutableStateFlow("") }
    val hamlibTuneTarget = remember { java.util.concurrent.atomic.AtomicLong(0) }
    val hamlibTuneStatus = remember { kotlinx.coroutines.flow.MutableStateFlow("") }
    val hamlibTuneMessage by hamlibTuneStatus.collectAsState()
    val hamlibTuning = hamlibTuneMessage == "Tuning…"
    fun requestHamlibTune(dial: Dial) {
        val model = hamlibLive?.model ?: return
        if (HamlibCatalog.tuneMode(model, dial) == null || hamlibTuning || !foreground || audio.active || cat.releaseWarning) return
        rx.stop()
        hamlibTuneStatus.value = "Tuning…"
        hamlibTuneTarget.set(dial.hz)
    }
    var hamlibPowerSelected by remember(hamlibLive) { mutableStateOf(false) }
    val hamlibReadback by hamlibResult.collectAsState()
    val hamlibLine = hamlibReadback.lineSequence().firstOrNull().orEmpty()
    val hamlibHz = if (hamlibMode && foreground && hamlibLive != null && !hamlibTuning) Regex("^([1-9][0-9]*) Hz /").find(hamlibLine)?.groupValues?.get(1)?.toLongOrNull() else null
    val hamlibPowerMw = if (hamlibHz != null && hamlibLive?.model?.let(HamlibCatalog::supportsPtt) == true)
        RfPower.hamlibReadback(hamlibLine)
        else null
    val rxOnlySettings = if (hamlibMode)
        HamlibCatalog.rxOnlySettings(hamlibLive?.model ?: selectedHamlibModel, hamlibHz, s.frequency.toIntOrNull() ?: 1500)
        else cat.rxOnly
    LaunchedEffect(hamlibPowerMw, hamlibPowerSelected, audio.active) {
        if (!hamlibPowerSelected && !audio.active) hamlibPowerMw?.let {
            val best = RfPower.bestMatch(it)
            if (best != s.power) update(s.copy(power = best))
        }
    }
    LaunchedEffect(foreground, hamlibMode, hamlibLive) {
        val request = hamlibLive
        if (!foreground || !hamlibMode || request == null) {
            if (request != null) hamlibResult.value = ""
            hamlibTuneTarget.set(0)
            if (hamlibTuneStatus.value == "Tuning…") hamlibTuneStatus.value = "Tune cancelled"
            return@LaunchedEffect
        }
        hamlibPolling = true
        hamlibResult.value = ""
        val ptt = if (HamlibCatalog.supportsPtt(request.model)) HamlibPttSession(request.pttLeadMs, model = request.model) else null
        if (ptt != null) cat.attachHamlib(ptt)
        try {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val job = coroutineContext[kotlinx.coroutines.Job]
                val observer = java.util.function.Predicate<String> { sample ->
                    if (job?.isActive != true) false
                    else {
                        hamlibResult.value = sample
                        // Check at short intervals so a new PTT reservation wakes the worker promptly.
                        if (ptt?.urgentPolling == true) Thread.sleep(20)
                        else {
                            val loops = if (ptt?.fastPolling == true) 10 else 50
                            repeat(loops) {
                                if (job.isActive && ptt?.urgentPolling != true) Thread.sleep(20)
                            }
                        }
                        job.isActive
                    }
                }
                val tune = if (HamlibCatalog.supportsTune(request.model)) java.util.function.LongSupplier {
                    if (job?.isActive == true) {
                        if (ptt?.fastPolling == true) ptt.nextCommand()
                        else hamlibTuneTarget.getAndSet(0).let { if (it != 0L) it else ptt?.nextCommand() ?: 0L }
                    } else 0L
                } else null
                var pendingTuneResult: String? = null
                val report = java.util.function.Consumer<String> { result ->
                    // Keep the RX capture stopped until the subsequent real frequency poll.
                    if (result.startsWith("PTT")) ptt?.onResult(result)
                    else pendingTuneResult = result
                }
                val liveObserver = java.util.function.Predicate<String> { sample ->
                    if (job?.isActive == true) {
                        ptt?.onSample(sample)
                        hamlibResult.value = sample
                        pendingTuneResult?.let { hamlibTuneStatus.value = it; pendingTuneResult = null }
                    }
                    observer.test(sample)
                }
                runCatching { HamlibUsbRead.read(context.applicationContext, request.model, request.baud,
                    request.dtr, request.rts, request.timeout, observer = liveObserver, tune = tune, tuneResult = report, usbDeviceName = request.usbDeviceName, usbPortIdentity = request.usbPortIdentity) }.getOrElse { "ERROR: " + (it.message ?: "USB read failed") }
            }
            hamlibResult.value = result
            hamlibLive = null
        } finally {
            if (ptt != null) {
                ptt.disconnected()
                if (audio.active) audio.stop("Hamlib CAT disconnected")
                cat.detachHamlib(ptt)
            }
            hamlibTuneTarget.set(0)
            if (hamlibTuneStatus.value == "Tuning…") hamlibTuneStatus.value = "Tune cancelled / connection lost"
            hamlibPolling = false
        }
    }
    var verboseInfo by remember { mutableStateOf(languagePrefs.getBoolean("verbose_info", false)) }
    var waterfallGain by remember { mutableFloatStateOf(languagePrefs.getFloat("waterfall_gain", 0f)) }
    var waterfallBlack by remember { mutableFloatStateOf(languagePrefs.getFloat("waterfall_black", -100f)) }
    LaunchedEffect(foreground, cat.none, cat.network, cat.host, cat.port, cat.radio, cat.baud, catManuallyDisconnected) {
        // Debounce endpoint edits; never enable CAT PTT automatically.
        if (foreground && !catManuallyDisconnected && !cat.none && !audio.active && !cat.active && !cat.releaseWarning) {
            delay(750)
            if (!catManuallyDisconnected && !cat.active && !audio.active && !cat.none && !cat.releaseWarning) cat.connect()
        }
    }
    LaunchedEffect(cat.active, cat.frequency, cat.powerSync, cat.tuning, audio.active, cat.none, cat.network, cat.radio) {
        if (!audio.active && !cat.tuning && cat.powerSync) cat.refreshPower()
    }
    LaunchedEffect(cat.power.reading, cat.powerSync, audio.active) {
        if (cat.powerSync && !audio.active) cat.power.reading?.let {
            if (it.dial == cat.frequency) {
                val best = RfPower.bestMatch(it.milliwatts)
                if (best != s.power) update(s.copy(power = best))
            }
        }
    }
    val manualMode = cat.none && !hamlibMode
    val manualDial = Dial.manual.firstOrNull { it.hz == manualDialHz }
    val rxMetadata = when {
        hamlibMode -> hamlibHz?.let { RxMetadata.hamlib(s.call, s.grid, hamlibLine) }
        manualMode -> RxMetadata.manual(s.call, s.grid, manualDialHz)
        else -> cat.rxDialFrequency?.let { RxMetadata(s.call, s.grid, it) }
    }
    LaunchedEffect(rxMetadata) { rx.stop() }
    val languageCodes = listOf("system", "de", "en", "fr")
    var language by remember { mutableStateOf(languagePrefs.getString("language", "system")?.takeIf { it in languageCodes } ?: "system") }
    val ui = remember(context, language, systemLanguage) {
        val effective = if (language == "system") systemLanguage.takeIf { it in listOf("de", "en", "fr") } ?: "en" else language
        UiText(context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(effective)) }))
    }
    var gpsStatus by remember { mutableStateOf<((UiText) -> String)?>(null) }
    fun getLocator() {
        gpsStatus = { it(R.string.wspr_location_acquiring) }
        locator.request { result -> result.fold(onSuccess = { location ->
            val grid = Maidenhead.locator(location.latitude, location.longitude)
            update(s.copy(grid = grid))
            val age = LocatorController.ageSeconds(location)
            gpsStatus = { text -> text(R.string.wspr_location_result, grid, location.latitude, location.longitude, location.accuracy, age) }
        }, onFailure = { gpsStatus = { text -> text(R.string.wspr_location_failed, it.message ?: text(R.string.wspr_unknown_error)) } }) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) getLocator() else gpsStatus = { it(R.string.wspr_location_permission) }
    }
    var micGranted by remember { mutableStateOf(false) }
    var micRequested by rememberSaveable { mutableStateOf(false) }
    val rxPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        if (!granted) rx.stop("Microphone permission denied")
    }
    LaunchedEffect(foreground) {
        if (foreground) {
            micGranted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!micGranted && !micRequested) {
                micRequested = true
                rxPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    LaunchedEffect(foreground, micGranted, audio.playing, cat.tuning, hamlibTuning, s.input, s.frequency, rxMetadata) {
        if (foreground && micGranted && !audio.playing && !cat.tuning && !hamlibTuning) {
            while (true) {
                if (!rx.active && !audio.playing && !cat.tuning) rx.start(s.input, s.frequency.toIntOrNull() ?: 1500, audio, rxMetadata)
                delay(2000)
            }
        }
    }
    val developerMode = remember(context) {
        runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }
            .getOrNull()?.trim()?.lowercase(Locale.ROOT) in setOf("sedna", "titan")
    }
    val pager = rememberPagerState(pageCount = { if (developerMode) 4 else 3 })
    val tab = pager.currentPage
    val navScope = rememberCoroutineScope()
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while(true) { now = Instant.now(); delay(200) } }
    LaunchedEffect(foreground) { if (foreground) while (true) { audio.refreshMediaVolume(); delay(1000) } }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC) }
    val scheduledTx = audio.nextTxSlot?.let(Instant::ofEpochMilli)
    val nextPossibleTx = Instant.ofEpochMilli(WsprAudio.nextSlot(now.toEpochMilli() + audio.txLeadMs + 500L))
    val txCountdown = scheduledTx ?: nextPossibleTx
    val txSeconds = ((txCountdown.toEpochMilli() - now.toEpochMilli()).coerceAtLeast(0L) + 999L) / 1000L
                    val encoded = remember(s) { s.messages().distinct().map { message -> runCatching { WsprEncoder.encode(message).joinToString("") } } }
    val waitingForFirstTx = audio.active && !audio.playing && audio.completed == 0 && !audio.tuningTone
    var txWaitStart by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(waitingForFirstTx) {
        txWaitStart = if (waitingForFirstTx) System.currentTimeMillis() else null
    }
    var rxWaitStart by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(rx.active) {
        rxWaitStart = if (rx.active) System.currentTimeMillis() else null
    }
    Scaffold(topBar = {
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (audio.playing) {
                    LinearProgressIndicator(progress = { if (audio.tuningTone) audio.progress else (Math.floorMod(now.toEpochMilli(), 120000L) / 120000f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Color(0xFFE53935))
                }
                if (tab == 0 && waitingForFirstTx) {
                    // Show the wait for the actual scheduled TX slot, not the RX capture slot.
                    val end = txCountdown.toEpochMilli()
                    val start = (txWaitStart ?: now.toEpochMilli()).coerceIn(end - 120000L, end)
                    val left = ((start - (end - 120000L)) / 120000f).coerceIn(0f, 1f)
                    val right = ((now.toEpochMilli() - (end - 120000L)) / 120000f).coerceIn(left, 1f)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                        drawRect(Color(0xFFE53935).copy(alpha = 0.18f))
                        drawRect(Color(0xFFE53935), topLeft = androidx.compose.ui.geometry.Offset(size.width * left, 0f),
                            size = androidx.compose.ui.geometry.Size(size.width * (right - left), size.height))
                    }
                } else if (rx.active && !audio.playing) {
                    val firstSlot = rx.firstEligibleSlotMillis
                    if (firstSlot != null) {
                        val timing = RxTiming.progress(now.toEpochMilli(), firstSlot)
                        if (timing.waiting) {
                            val start = (rxWaitStart ?: now.toEpochMilli()).coerceIn(firstSlot - 120000L, firstSlot)
                            val left = ((start - (firstSlot - 120000L)) / 120000f).coerceIn(0f, 1f)
                            val right = ((now.toEpochMilli() - (firstSlot - 120000L)) / 120000f).coerceIn(left, 1f)
                            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                                drawRect(Color(0xFF32B65C).copy(alpha = 0.18f))
                                drawRect(Color(0xFF32B65C), topLeft = androidx.compose.ui.geometry.Offset(size.width * left, 0f),
                                    size = androidx.compose.ui.geometry.Size(size.width * (right - left), size.height))
                            }
                        } else LinearProgressIndicator(progress = { timing.fraction }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF32B65C))
                    }
                }
            }
        }
    }, bottomBar = { Column {
        if (tab == 0) { Surface(tonalElevation = 3.dp) { Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(modifier = Modifier.weight(1f), onClick = { audio.arm(s) }, enabled = (!hamlibMode || (hamlibLive?.model?.let(HamlibCatalog::supportsPtt) == true && cat.hamlibTxReady && cat.hamlibBandAllowsTx(s.frequency.toIntOrNull() ?: 0) && !hamlibTuning)) && !cat.rxOnly && !audio.active && !cat.tuning && !cat.tuneFailed && !cat.releaseWarning && cat.powerReady(s.power) && s.errors().isEmpty() && encoded.isNotEmpty() && encoded.all { it.isSuccess }) { Text(ui(R.string.wspr_start_tx)) }; OutlinedButton(modifier = Modifier.weight(1f), onClick = { audio.stop() }, enabled = audio.active) { Text(ui(R.string.wspr_stop)) } }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { audio.tune(s) },
                        enabled = foreground && !rxOnlySettings && !audio.active && !cat.tuning && !hamlibTuning &&
                            !cat.tuneFailed && !cat.releaseWarning && cat.powerReady(s.power) &&
                            (!hamlibMode || (cat.hamlibTxReady && cat.hamlibBandAllowsTx(s.frequency.toIntOrNull() ?: 0))) &&
                            (s.frequency.toIntOrNull() ?: 0) in 200..3000) { Text(ui(R.string.tune_audio)) }
                    Text(ui.status(audio.status))
                    Text(ui(R.string.wspr_completed, audio.completed.toString(), audio.skipped.toString()))

        } } }
        if (tab == 1 && rx.active) {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val firstSlot = rx.firstEligibleSlotMillis
                    if (firstSlot == null) {
                        Text(ui(R.string.wspr_rx_sync), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val timing = RxTiming.progress(now.toEpochMilli(), firstSlot)
                        Text(ui(if (timing.waiting) R.string.wspr_rx_countdown else R.string.wspr_rx_slot_progress, timing.seconds), style = MaterialTheme.typography.bodyMedium)

                    }
                }
            }
        }
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (developerMode) listOf("TX", "RX", "⚙", "Debug") else listOf("TX", "RX", "⚙")).forEachIndexed { index, label ->
                    val selected = tab == index
                    TextButton(onClick = { navScope.launch { pager.animateScrollToPage(index) } },
                        modifier = Modifier.weight(1f).height(48.dp).semantics {
                            this.selected = selected
                            role = Role.Tab
                            contentDescription = if (index == 2) ui(R.string.wspr_settings) else label
                        }, colors = ButtonDefaults.textButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)) {
                        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    } }) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().padding(padding),
            verticalAlignment = Alignment.Top) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("WSPR for Android", style = MaterialTheme.typography.headlineSmall)
                Text(ui(R.string.wspr_version, context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"), style = MaterialTheme.typography.labelMedium)
                Text(fmt.format(now), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                when {
                    scheduledTx != null -> Text(ui(R.string.wspr_next_tx, fmt.format(scheduledTx), txSeconds.toString()))
                    audio.tuningTone -> Text(ui(R.string.tune_audio))
                    audio.playing -> Text(ui(R.string.wspr_transmitting))
                    audio.active -> Text(ui(R.string.wspr_tx_preparing))
                    else -> Text(ui(R.string.wspr_possible_tx, fmt.format(nextPossibleTx), txSeconds.toString()))
                }
                if (cat.releaseWarning) Text(ui(R.string.ptt_unconfirmed), color = MaterialTheme.colorScheme.error)
                if (hamlibMode) {
                    Text("Hamlib · " + when {
                        hamlibHz != null -> "Connected"
                        hamlibLive != null -> "Connecting…"
                        hamlibPolling -> "Disconnecting…"
                        hamlibReadback.isNotBlank() -> "Error / disconnected"
                        else -> "Disconnected"
                    })
                    if (hamlibHz != null) {
                        if (page == 0 && !cat.hamlibBandAllowsTx(s.frequency.toIntOrNull() ?: 0))
                            Text(ui(R.string.hamlib_rx_only), color = MaterialTheme.colorScheme.error)
                        Text(ui(R.string.cat_frequency, hamlibHz))
                        Text(hamlibLine.substringAfter(" / "))
                    }
                    if (hamlibTuneMessage.isNotBlank()) Text(hamlibTuneMessage,
                        color = if (hamlibTuneMessage.startsWith("Tune failed") || hamlibTuneMessage.startsWith("Tune not") || hamlibTuneMessage.startsWith("RF power setting failed") || hamlibTuneMessage.startsWith("RF power not verified")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    if (page == 1 && hamlibLive?.model?.let(HamlibCatalog::supportsTune) == true) {
                        val model = requireNotNull(hamlibLive).model
                        val bands = HamlibCatalog.bands(model)
                        val labels = bands.map { HamlibCatalog.bandLabel(model, it, s.frequency.toIntOrNull() ?: 0, ui(R.string.hamlib_rx_only)) }
                        if (bands.isEmpty()) Text(ui(R.string.hamlib_no_bands))
                        else Choice(labels.getOrNull(bands.indexOfFirst { it.hz == hamlibHz }) ?: ui(R.string.dial_choose),
                            labels, enabled = hamlibHz != null && !hamlibTuning && !audio.active && !cat.releaseWarning) { label ->
                            requestHamlibTune(bands[labels.indexOf(label)])
                        }
                    }
                } else if (cat.active || page == 2) {
                    val hz = cat.frequency
                    Text(if (hz != null) ui(R.string.cat_frequency, hz) else ui(cat.status))
                    if (cat.handheldUsb && cat.active) Text(ui(cat.status))
                    if ((cat.handheldUsb || verboseInfo) && cat.detail.isNotBlank()) Text(cat.detail, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                when(page) {
                    0 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) { Switch(s.repeat, { update(s.copy(repeat = it)) }, enabled = !audio.active); Spacer(Modifier.width(10.dp)); Text(ui(R.string.wspr_repeat)) }
                        run {
                            Text(ui(R.string.wspr_probability, s.txProbability))
                            Slider(s.txProbability.toFloat(), { update(s.copy(txProbability = it.toInt().coerceIn(1,100))) }, valueRange = 1f..100f, enabled = s.repeat && !audio.active)
                        }
                        TxReportTable(reports, ui)
                        Text(ui(R.string.wspr_message_type))
                        val typeLabels = MessageType.entries.map { type -> ui(when (type) {
                            MessageType.TYPE1 -> R.string.wspr_type1
                            MessageType.TYPE2 -> R.string.wspr_type2
                            MessageType.TYPE3 -> R.string.wspr_type3
                            else -> R.string.wspr_type_auto
                        }) }
                        Choice(typeLabels[s.type.ordinal], typeLabels) { label -> update(s.copy(type = MessageType.entries[typeLabels.indexOf(label)])) }
                        if (s.type == MessageType.AUTO) {
                            Text("Type 1/2 : Type 3")
                            Choice("${s.autoRatio}:1", (1..4).map { "$it:1" }, enabled = !audio.active) { update(s.copy(autoRatio = it.substringBefore(":").toInt())) }
                        }
                        OutlinedTextField(s.frequency, { update(s.copy(frequency = it.filter(Char::isDigit).take(4))) }, label = { Text(ui(R.string.wspr_frequency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text(ui(R.string.wspr_audio_level, s.level))
                        Slider(s.level.toFloat(), { update(s.copy(level = it.toInt())) }, valueRange = 0f..100f)
                        Text(ui(R.string.android_media_volume, audio.mediaVolumePercent), style = MaterialTheme.typography.bodySmall)
                        Text(ui(R.string.android_media_volume_control), style = MaterialTheme.typography.bodySmall)
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text(ui(R.string.wspr_preview)); s.messages().distinct().forEach { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }; s.errors().forEach { Text(ui.status(it), color = MaterialTheme.colorScheme.error) } } }
                        if(s.type == MessageType.TYPE3) Text(ui(R.string.wspr_hash_hint))
                        Text(ui(R.string.wspr_tx_hint))
                    }
                    1 -> {
                        Text(ui(R.string.wspr_receiver), style = MaterialTheme.typography.titleLarge)
                        Text(ui(R.string.wspr_input, if (s.input.isEmpty()) ui(R.string.wspr_android_default) else audio.selectedLabel(s.input, audio.inputs)))
                        if (!micGranted) TextButton(onClick = { rxPermission.launch(Manifest.permission.RECORD_AUDIO) }) {
                            Text(ui(R.string.rx_allow_mic))
                        }
                        Text(ui.status(rx.status))
                        if (manualMode) {
                            Text(manualDial?.let { ui(R.string.manual_dial_current, it.label) }
                                ?: ui(R.string.manual_dial_unselected))
                        }
                        Text(ui(R.string.wspr_rms, rx.level))
                        LinearProgressIndicator(progress = { ((rx.level + 80f) / 80f).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth())
                        Waterfall(rx.rows, if (rx.rows.isEmpty()) s.frequency.toIntOrNull()?.coerceIn(200,3000) ?: 1500 else rx.center, waterfallGain, waterfallBlack)

                        Text(ui(R.string.waterfall_gain, waterfallGain.toInt()))
                        Slider(waterfallGain, { waterfallGain = it; languagePrefs.edit().putFloat("waterfall_gain", it).apply() }, valueRange = -30f..30f)
                        Text(ui(R.string.waterfall_black, waterfallBlack.toInt()))
                        Slider(waterfallBlack, { waterfallBlack = it; languagePrefs.edit().putFloat("waterfall_black", it).apply() }, valueRange = -140f..-60f)
                        TextButton(onClick = {
                            waterfallGain = 0f; waterfallBlack = -100f
                            languagePrefs.edit().remove("waterfall_gain").remove("waterfall_black").apply()
                        }) { Text(ui(R.string.waterfall_reset)) }

                        if (rx.decoding) { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()); Text(ui(R.string.wspr_rx_decoding)) }
                        if (rx.decodeError) Text(ui(R.string.wspr_rx_decode_error), color = MaterialTheme.colorScheme.error)
                        rx.lastDecodedSlot?.let { Text(ui(R.string.wspr_rx_count, fmt.format(Instant.ofEpochMilli(it)), rx.lastDecodedCount)) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ui(R.string.wspr_rx_spots), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { rx.clearSpots() }, enabled = rx.spots.isNotEmpty()) { Text(ui(R.string.wspr_rx_clear)) }
                        }
                        Text(ui(R.string.wspr_rx_info), style = MaterialTheme.typography.bodySmall)
                        if (rx.spots.isEmpty()) Text(ui(R.string.wspr_rx_none))
                        else Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rx.spots.forEachIndexed { index, spot ->
                                if (index != 0) HorizontalDivider()
                                Text(listOf(spot.call, spot.grid, "${spot.dbm} dBm").filter { it.isNotEmpty() }.joinToString("  "), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                Text(if (spot.quality.isFinite()) ui(R.string.wspr_rx_detail, fmt.format(Instant.ofEpochMilli(spot.utcMillis)), spot.hz, spot.dt, spot.quality * 100) else ui(R.string.wspr_rx_native_detail, fmt.format(Instant.ofEpochMilli(spot.utcMillis)), spot.hz, spot.dt), style = MaterialTheme.typography.bodySmall)
                                spot.dialHz?.let { dial ->
                                    val band = Dial.manual.minByOrNull { kotlin.math.abs(it.hz - dial) }?.takeIf { kotlin.math.abs(it.hz - dial) <= 3000 }?.band.orEmpty()
                                    Text(String.format(Locale.ROOT, "%.6f MHz%s", (dial + spot.hz) / 1e6, if (band.isEmpty()) "" else " · $band"), color = MaterialTheme.colorScheme.primary)
                                }
                                spot.snrDb?.let { Text(ui(R.string.wspr_rx_snr, it), style = MaterialTheme.typography.bodySmall) }
                            }
                        } }

                    }
                    2 -> {
                        Text(ui(R.string.station_settings), style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(s.call, { update(s.copy(call = it.trim().uppercase(Locale.ROOT).take(16))) }, label = { Text(ui(R.string.wspr_callsign)) }, singleLine = true, enabled = !audio.active, modifier = Modifier.fillMaxWidth())
                        run {
                            OutlinedTextField(
                                value = s.grid,
                                onValueChange = { v ->
                                    update(s.copy(grid = formatGrid(v).take(6)))
                                },
                                label = { Text(ui(R.string.station_grid)) },
                                enabled = !audio.active,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = {
                                    IconButton(onClick = {
                                        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) getLocator()
                                        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }, enabled = !audio.active, modifier = Modifier.semantics { contentDescription = ui(R.string.wspr_get_locator) }) {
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
                            gpsStatus?.let { Text(it(ui), style = MaterialTheme.typography.bodySmall) }
                        }
                        HorizontalDivider()
                        OutlinedButton(onClick = onDemo, enabled = !hamlibReading && !hamlibPolling && hamlibLive == null && !audio.active && !cat.tuning && !cat.power.busy && !cat.releaseWarning, modifier = Modifier.fillMaxWidth()) { Text(ui(R.string.demo_enter)) }
                        Text(ui(R.string.demo_description))
                        PrivacyLink(ui)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(verboseInfo, { verboseInfo = it; languagePrefs.edit().putBoolean("verbose_info", it).apply() })
                            Spacer(Modifier.width(10.dp))
                            Text(ui(R.string.verbose_info))
                        }
                        SplashSetting(ui.language)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(uploader.enabled, { uploader.enable(it) })
                            Spacer(Modifier.width(10.dp))
                            Text(ui(R.string.upload_enable))
                        }
                        HorizontalDivider()
                        Text(ui(R.string.wspr_language), style = MaterialTheme.typography.titleLarge)
                        val languages = listOf(ui(R.string.wspr_system_language), "Deutsch", "English", "Français")
                        Choice(languages[languageCodes.indexOf(language)], languages) { label ->
                            language = languageCodes[languages.indexOf(label)]
                            languagePrefs.edit().putString("language", language).apply()
                        }
                        HorizontalDivider()
                        Text("CAT", style = MaterialTheme.typography.titleLarge)

                        val modes = listOf("None (Audio / VOX)", "Native USB CAT", "Hamlib USB CAT", "rigctld (TCP)")
                        Text("CAT backend")
                        Choice(modes[if (hamlibMode) 2 else if (cat.none) 0 else if (cat.network) 3 else 1], modes,
                            enabled = !hamlibReading && !hamlibPolling && hamlibLive == null && !audio.active && !cat.tuning && !cat.power.busy && !cat.releaseWarning) {
                            rx.stop(); audio.stop()
                            val index = modes.indexOf(it)
                            manualDialHz = null
                            catManuallyDisconnected = false
                            hamlibMode = index == 2
                            hamlibResult.value = ""
                            hamlibTuneStatus.value = ""
                            cat.transport(listOf("none", "usb", "none", "network")[index])
                        }
                        if (hamlibMode) {
                            if (!rxOnlySettings) Text("TX requires confirmed CAT PTT, USB/data mode and RF power.")
                            if (!rxOnlySettings && cat.hamlibTx && !cat.hamlibTxReady && !audio.active)
                                Text("Waiting for Hamlib PTT OFF confirmation.")
                            HamlibCatalogSettings(cat.none && !audio.active,
                                hamlibReading || hamlibPolling || hamlibLive != null, verboseInfo, { hamlibReading = it },
                                onConnect = { hamlibTuneStatus.value = ""; hamlibLive = it }, live = hamlibLive != null,
                                onDisconnect = { rx.stop(); audio.stop(); hamlibTuneTarget.set(0); hamlibLive = null; hamlibResult.value = "" },
                                 liveReadback = hamlibReadback, onModelSelected = { selectedHamlibModel = it })
                            if (hamlibLive?.model?.let(HamlibCatalog::supportsTune) == true) {
                                val model = requireNotNull(hamlibLive).model
                                val bands = HamlibCatalog.bands(model)
                                val labels = bands.map { HamlibCatalog.bandLabel(model, it, s.frequency.toIntOrNull() ?: 0, ui(R.string.hamlib_rx_only)) }
                                Text(ui(R.string.dial_choose))
                                if (bands.isEmpty()) Text(ui(R.string.hamlib_no_bands))
                                else Choice(labels.getOrNull(bands.indexOfFirst { it.hz == hamlibHz }) ?: ui(R.string.dial_choose),
                                    labels, enabled = hamlibHz != null && !hamlibTuning && !audio.active && !cat.releaseWarning) { label ->
                                    requestHamlibTune(bands[labels.indexOf(label)])
                                }
                                if (hamlibLive?.model?.let(HamlibCatalog::isThd74) == true) Text("Band B / VFO; use a fine tuning step that matches the WSPR dial frequency.")
                            }
                        } else if (cat.none) {
                            Text(ui(R.string.cat_none_hint))
                            Text(ui(R.string.manual_dial_choose))
                            val unselected = ui(R.string.manual_dial_unselected)
                            Choice(manualDial?.label ?: unselected, listOf(unselected) + Dial.manual.map { it.label },
                                enabled = !audio.active && !cat.releaseWarning) { label ->
                                val next = Dial.manual.firstOrNull { it.label == label }?.hz
                                if (next != manualDialHz) {
                                    // Never report a partially captured slot under a different band.
                                    rx.stop()
                                    manualDialHz = next
                                }
                            }
                            Text(ui(R.string.manual_dial_hint))
                        } else {
                        val nativeManufacturer = cat.radio.label.substringBefore(" ")
                        val nativeManufacturers = CatRadio.entries.map { it.label.substringBefore(" ") }.distinct().sorted()
                        Text("Manufacturer")
                        Choice(nativeManufacturer, nativeManufacturers, enabled = !audio.active && !cat.power.busy) { manufacturer ->
                            val model = CatRadio.entries.first { it.label.substringBefore(" ") == manufacturer }
                            rx.stop(); catManuallyDisconnected = false; cat.select(model, model.baud)
                        }
                        Text("Transceiver")
                        Choice(cat.radio.label, CatRadio.entries.filter { it.label.substringBefore(" ") == nativeManufacturer }.map { it.label }, enabled = !audio.active && !cat.power.busy) { label ->
                            val model = CatRadio.entries.first { it.label == label }
                            rx.stop(); catManuallyDisconnected = false; cat.select(model, model.baud)
                        }
                        if (cat.rxOnly) Text(ui(R.string.cat_handheld_rx_only))
                        if (cat.handheldUsb) Text(ui(R.string.cat_handheld_hint))
                        if (cat.network) {
                            OutlinedTextField(cat.host, { catManuallyDisconnected = false; cat.endpoint(it, cat.port) }, label = { Text(ui(R.string.rig_host)) }, singleLine = true, enabled = !audio.active, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(cat.port, { catManuallyDisconnected = false; cat.endpoint(cat.host, it) }, label = { Text(ui(R.string.rig_port)) }, singleLine = true, enabled = !audio.active, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                            Text(ui(R.string.rig_hint))
                            if (!rxOnlySettings) Row(verticalAlignment = Alignment.CenterVertically) {
                                 Switch(cat.pttEnabled, { cat.pttEnabled = it }, enabled = !audio.active)
                                Text(ui(R.string.rig_ptt))
                            }
                        } else {
                        if (!rxOnlySettings && cat.radio in setOf(CatRadio.FTX1, CatRadio.X6100)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(cat.pttEnabled, { cat.pttEnabled = it }, enabled = !audio.active)
                                Spacer(Modifier.width(10.dp))
                                Text(if (cat.radio == CatRadio.X6100) "Enable CAT PTT for WSPR (X6100)" else ui(R.string.ptt_enable))
                            }
                        }
                        val rates = if (cat.radio.handheld) listOf(4800, 9600, 19200, 38400, 57600, 115200)
                            else if (cat.radio == CatRadio.FT897) listOf(4800, 9600, 38400)
                            else if (cat.radio == CatRadio.TS480) listOf(4800, 9600, 19200, 38400, 57600, 115200)
                            else listOf(4800, 9600, 19200, 38400, 115200)
                        Text("Baud rate")
                         Choice("${cat.baud} Bd", rates.map { "$it Bd" }, enabled = !audio.active) { catManuallyDisconnected = false; cat.select(cat.radio, it.substringBefore(" ").toInt()) }
                        }
                        Text(ui(cat.status))
                         if (cat.active) Button(onClick = {
                             catManuallyDisconnected = true
                             rx.stop(); audio.stop(); cat.stop()
                         }, enabled = !audio.active && !cat.releaseWarning) { Text(ui(R.string.cat_disconnect)) }
                         else Button(onClick = { catManuallyDisconnected = false; cat.connect() },
                             enabled = !audio.active && !cat.releaseWarning) { Text(ui(R.string.cat_connect)) }
                        if (!rxOnlySettings) {
                         Row(verticalAlignment = Alignment.CenterVertically) {
                             Switch(cat.powerSync, { cat.configurePowerSync(it) }, enabled = cat.powerSupported && !audio.active && !cat.tuning && !cat.power.busy)
                            Spacer(Modifier.width(10.dp))
                            Text(ui(R.string.rf_power_sync))
                        }
                        Text(ui(if (cat.powerSupported) R.string.rf_power_hint else R.string.rf_power_unsupported))
                        if (cat.powerSupported && verboseInfo) Text(ui(R.string.rf_power_hint_verbose))
                         }
                        Text(ui(R.string.dial_choose))
                        val bands = if (cat.network && !cat.rxOnly) Dial.all else Dial.forRadio(cat.radio)
                        val current = bands.firstOrNull { it.hz == cat.frequency }
                        val prompt = if (cat.active) R.string.dial_choose else R.string.dial_connect
                        Choice(current?.label ?: ui(prompt), bands.map { it.label },
                            enabled = cat.frequency != null && !audio.active && !cat.tuning && !cat.power.busy && !cat.releaseWarning) { label ->
                            if (!audio.active) {
                                rx.stop()
                                cat.tune(bands.first { it.label == label })
                            }
                        }
                        if (cat.tuning) Text(ui(R.string.dial_tuning))
                        if (cat.tuneFailed) Text(ui(R.string.dial_failed), color = MaterialTheme.colorScheme.error)
                        }
                        if (!rxOnlySettings) {
                         Text(ui(R.string.wspr_power))
                        val availablePowers = if (hamlibMode) Station.powers.filter { it <= 50 } else Station.powers
                        val powerLabels = availablePowers.map { p -> "$p dBm · ${String.format(Locale.US, "%.3g", 10.0.pow(if(p<30) p/10.0 else (p-30)/10.0))} ${if(p<30) "mW" else "W"}" }
                        Choice(powerLabels.getOrElse(availablePowers.indexOf(s.power)) { ui(R.string.wspr_invalid_power) }, powerLabels,
                            enabled = if (hamlibMode) hamlibLive?.model?.let(HamlibCatalog::supportsPtt) == true && hamlibHz != null && cat.hamlibTxReady && !hamlibTuning && !audio.active && !cat.releaseWarning else !audio.active && !cat.tuning && (!cat.powerSync || (cat.active && !cat.power.busy && cat.power.reading?.dial == cat.frequency))) {
                            val dbm = availablePowers[powerLabels.indexOf(it)]
                            if (hamlibMode) {
                                // A hardware readback may disagree, but must not overwrite an explicit choice.
                                hamlibPowerSelected = true
                                update(s.copy(power = dbm))
                                hamlibTuneStatus.value = "Tuning…"
                                hamlibTuneTarget.set(-RfPower.milliwatts(dbm).toLong())
                            } else if (cat.powerSync) cat.setPower(dbm) else update(s.copy(power = dbm))
                        }
                        if (hamlibMode && hamlibPowerMw != null) {
                            Text(ui(R.string.rf_power_readback, hamlibPowerMw / 1000.0))
                            if (!hamlibTuning && !cat.powerReady(s.power))
                                Text(ui(R.string.hamlib_power_mismatch), color = MaterialTheme.colorScheme.error)
                        }
                        if (cat.powerSync) {
                            val reading = cat.power.reading
                            if (reading != null && reading.dial == cat.frequency) {
                                Text(ui(R.string.rf_power_readback, reading.milliwatts / 1000.0))
                                if (!cat.power.busy && !cat.powerReady(s.power))
                                    Text(ui(R.string.hamlib_power_mismatch), color = MaterialTheme.colorScheme.error)
                            } else Text(ui(if (cat.power.failed) R.string.rf_power_failed else R.string.rf_power_wait),
                                color = if (cat.power.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            TextButton(onClick = { cat.refreshPower() }, enabled = cat.active && !audio.active && !cat.power.busy && !cat.tuning) {
                                Text(ui(R.string.rf_power_refresh))
                            }
                        }
                        }
                         Text(ui(R.string.wspr_interfaces), style = MaterialTheme.typography.titleLarge)
                        if (!rxOnlySettings) {
                             Text(ui(R.string.wspr_output_tx)); DeviceChoice(s.output, audio.outputs, audio, ui) { update(s.copy(output = it)) }
                         }
                        Text(ui(R.string.wspr_input_rx)); DeviceChoice(s.input, audio.inputs, audio, ui) { update(s.copy(input = it)) }
                        Text(ui(R.string.wspr_saved))
                        Text(ui(R.string.upload_hint))
                        if (verboseInfo) {
                            Text(ui(R.string.upload_hint_verbose))
                            if (uploader.lastResult.isNotBlank()) Text(uploader.lastResult)
                        }
                        Text(ui(R.string.upload_status, uploader.pending, uploader.uploaded, uploader.failed, uploader.skipped))

                    }
                    3 -> if (developerMode) {
                        Text("Debug", style = MaterialTheme.typography.titleLarge)
                        Text("CAT: " + if (hamlibMode) hamlibLine else ui(cat.status) + " " + cat.detail)
                        if (hamlibMode && hamlibReadback.contains("\n\n")) {
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(hamlibReadback.substringAfter("\n\n"), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("RX: " + ui.status(rx.status) + " · " + rx.route)
                        Text("TX: " + ui.status(audio.status))
                        Text(ui(R.string.upload_status, uploader.pending, uploader.uploaded, uploader.failed, uploader.skipped))
OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { audio.start(s.frequency.toIntOrNull() ?: 0, s.level, s.output) }, enabled = !hamlibMode && !cat.rxOnly && !audio.active && !cat.tuning && !cat.tuneFailed && !cat.powerSync && (s.frequency.toIntOrNull() ?: 0) in 200..3000) { Text(ui(R.string.wspr_test_tone)) }
                        if (audio.playing || audio.active) OutlinedButton(onClick = { audio.stop() }) { Text(ui(R.string.wspr_stop)) }
                        if (encoded.isNotEmpty()) {
                            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                                Text(ui(R.string.wspr_symbols))
                                encoded.forEach { result -> result.fold(onSuccess = { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) }, onFailure = { Text(ui(R.string.wspr_encoding_failed, it.message ?: ui(R.string.wspr_unknown_error)), color = MaterialTheme.colorScheme.error) }) }
                                Text(ui(R.string.wspr_fsk_info))
                            } }
                        }

                        Text(ui(R.string.wspr_waterfall_info))
                        Text(ui(R.string.wspr_rx_hash_info), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
@Composable private fun TxReportTable(reports: TxReports, ui: UiText) {
    Text(ui(R.string.tx_reports_title), style = MaterialTheme.typography.titleMedium)
    if (reports.slots.isEmpty()) Text(ui(R.string.tx_reports_idle))
    for (slot in reports.slots) {
        Text("${reportTime(slot.utc)} · ${slot.call} · ${slot.band?.label ?: ui(R.string.report_all_bands)}", style = MaterialTheme.typography.labelLarge)
        if (slot.spots.isNotEmpty()) {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                ReportRow(listOf(ui(R.string.tx_reporter), "Grid", "MHz", "dB", "km"))
                for (spot in slot.spots) ReportRow(listOf(spot.reporter, spot.locator,
                    String.format(Locale.ROOT, "%.6f", spot.hz / 1e6), spot.snr.toString(), spot.km.toString()))
            }
        }
        val state = when {
            slot.failed -> if (slot.finished) R.string.tx_reports_error else R.string.tx_reports_retry
            slot.spots.isNotEmpty() -> null
            slot.finished -> R.string.tx_reports_empty
            else -> R.string.tx_reports_wait
        }
        if (state != null) Text(ui(state), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun ReportRow(values: List<String>) {
    Row { values.forEachIndexed { index, value ->
        Text(value, Modifier.width(listOf(92, 68, 96, 42, 52)[index].dp), style = MaterialTheme.typography.bodySmall)
    } }
}

@Composable private fun Choice(selected: String, choices: List<String>, enabled: Boolean = true, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(selected + "  ▾") }; DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) { choices.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { open = false; onChoose(option) }) } } }
}

@Composable private fun DeviceChoice(selected: String, devices: List<android.media.AudioDeviceInfo>, audio: AudioController, ui: UiText, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text((if (selected.isEmpty()) ui(R.string.wspr_android_default) else audio.selectedLabel(selected, devices)) + "  ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(ui(R.string.wspr_android_default)) }, onClick = { open = false; onChoose("") })
            devices.forEach { device -> DropdownMenuItem(text = { Text(audio.label(device)) }, enabled = devices.count { audio.key(it) == audio.key(device) } == 1, onClick = { open = false; onChoose(audio.key(device)) }) }
        }
    }
}

@Composable internal fun Waterfall(rows: List<FloatArray>, center: Int, gain: Float, black: Float) {
    Canvas(Modifier.fillMaxWidth().height(260.dp)) {
        drawRect(Color(0xFF071525))
        val h = size.height / RxSpectrum.HISTORY_ROWS.toFloat()
        rows.asReversed().forEachIndexed { y, row ->
            val w = size.width / row.size
            row.forEachIndexed { x, db ->
                val color = Color(WaterfallPalette.rgb(db, gain, black))
                drawRect(color, topLeft = Offset(x * w, y * h), size = androidx.compose.ui.geometry.Size(w + 0.5f, h + 0.5f))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${center - 100} Hz"); Text("$center Hz"); Text("${center + 100} Hz")
    }
}

@Composable private fun HamlibChoice(selected: String, choices: List<String>, enabled: Boolean = true, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    OutlinedButton(onClick = { query = ""; open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(selected + "  ▾")
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(selected) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, label = { Text("Search") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    val filtered = choices.filter { it.contains(query.trim(), ignoreCase = true) }
                    Text("${filtered.size} / ${choices.size}")
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(filtered.size) { index ->
                            val option = filtered[index]
                            DropdownMenuItem(text = { Text(option) }, onClick = {
                                open = false
                                onChoose(option)
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    }
}

@Composable private fun HamlibCatalogSettings(usbAllowed: Boolean, reading: Boolean, verboseInfo: Boolean, setReading: (Boolean) -> Unit,
    onConnect: (HamlibLiveRequest) -> Unit, live: Boolean, onDisconnect: () -> Unit, liveReadback: String,
    onModelSelected: (HamlibCatalog.Model) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("hamlib_catalog", Context.MODE_PRIVATE) }
    val models = remember { HamlibCatalog.models }
    if (models.isEmpty()) { Text("Hamlib catalog unavailable: " + (HamlibCatalog.loadError ?: "Native catalog returned no models")); return }
    fun manufacturerName(name: String): String = when (name.trim().lowercase(Locale.ROOT).replace(" ", "")) {
        "rhode&schwarz", "rohde&schwarz" -> "Rohde & Schwarz"
        "yaesu" -> "Yaesu"
        else -> name.trim()
    }
    val manufacturers = remember(models) { models.map { manufacturerName(it.manufacturer) }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER) }
    var selected by remember { mutableStateOf(models.firstOrNull { it.id == prefs.getInt("model", -1) } ?: models.first()) }
    androidx.compose.runtime.SideEffect { onModelSelected(selected) }
    if (verboseInfo) Text("Hamlib 4.7.2 – ${models.size} models / ${manufacturers.size} manufacturers")
    Text("Manufacturer")
    HamlibChoice(manufacturerName(selected.manufacturer), manufacturers, enabled = !reading) { manufacturer ->
        selected = models.first { manufacturerName(it.manufacturer) == manufacturer }
        prefs.edit().putInt("model", selected.id).apply()
    }
    Text("Transceiver")
    val available = models.filter { manufacturerName(it.manufacturer) == manufacturerName(selected.manufacturer) }
    fun label(model: HamlibCatalog.Model) = "${model.name} (${model.id})"
    HamlibChoice(label(selected), available.map { label(it) }, enabled = !reading) { name ->
        selected = available.first { label(it) == name }
        prefs.edit().putInt("model", selected.id).apply()
    }
    var readback by remember(selected.id) { mutableStateOf("") }
    val rates = listOf(300, 600, 1200, 2400, 4800, 9600, 19200, 38400, 57600, 115200, 230400)
    var baud by remember(selected.id) { mutableIntStateOf(prefs.getInt("baud_${selected.id}", if (HamlibCatalog.isFtx(selected)) 38400 else if (HamlibCatalog.isX6100(selected)) 19200 else if (HamlibCatalog.isIcomUsb(selected)) 115200 else if (HamlibCatalog.isKnownYaesu(selected)) 38400 else if (HamlibCatalog.isThd74(selected)) 9600 else selected.maxBaud.takeIf { it in rates } ?: 9600).takeIf { it in rates } ?: 9600) }
    if (selected.id != 1) {
        Text("Baud rate")
        Choice("$baud Bd", rates.map { "$it Bd" }, enabled = !reading) {
            baud = it.substringBefore(" ").toInt()
            prefs.edit().putInt("baud_${selected.id}", baud).apply()
            readback = ""
        }
        if (!HamlibCatalog.supportsUsbRead(selected)) Text("Baud rate saved for this model; USB readback not yet implemented.")
    }
    var pttLeadMs by remember(selected.id) { mutableStateOf(prefs.getLong("ptt_lead_${selected.id}", HamlibCatalog.DEFAULT_PTT_LEAD_MS).takeIf { it in HamlibCatalog.pttLeadOptions } ?: HamlibCatalog.DEFAULT_PTT_LEAD_MS) }
    if (HamlibCatalog.supportsPtt(selected)) {
        Text("PTT lead time")
        Choice("$pttLeadMs ms", HamlibCatalog.pttLeadOptions.map { "$it ms" }, enabled = !reading) {
            pttLeadMs = it.substringBefore(' ').toLong()
            prefs.edit().putLong("ptt_lead_${selected.id}", pttLeadMs).apply()
        }
        if (verboseInfo) Text("Time before the scheduled WSPR audio start to request CAT PTT. Increase if PTT is not confirmed in time.")
    }
    val defaultDtr = !HamlibCatalog.isIcomUsb(selected) && !HamlibCatalog.genericUsb(selected)
    var dtr by remember(selected.id) { mutableStateOf(defaultDtr) }
    var savedUsbPort by remember(selected.id) {
        mutableStateOf(prefs.getString("cat_port_key_${selected.id}", null)?.let { key ->
            prefs.getString("cat_port_identity_${selected.id}", null)?.let { identity -> CatUsbSelection.Saved(key, identity) }
        })
    }
    var icomPorts by remember(selected.id) { mutableStateOf(emptyList<CatUsbSelection.Choice>()) }
    var genericPorts by remember(selected.id) { mutableStateOf(emptyList<CatUsbSelection.Choice>()) }
    LaunchedEffect(selected.id, reading) {
        if (HamlibCatalog.genericUsb(selected)) {
            while (true) {
                genericPorts = HamlibUsbRead.genericPorts(context)
                delay(1000)
            }
        } else if (HamlibCatalog.isIcomUsb(selected)) {
            while (true) {
                icomPorts = HamlibUsbRead.icomPorts(context)
                delay(1000)
            }
        }
    }
    var rts by remember(selected.id) { mutableStateOf(false) }
    var timeout by remember(selected.id) { mutableIntStateOf(2000) }
    val scope = rememberCoroutineScope()
    if (selected.id == 1) {
        Button(enabled = !reading, onClick = {
            setReading(true)
            scope.launch {
                try {
                    readback = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { HamlibCatalog.readDummy(selected) }.getOrElse { it.message ?: "Read failed" }
                    }
                } finally { setReading(false) }
            }
        }) { Text("Read Dummy frequency and mode") }
        Text(readback)
    }
    if (HamlibCatalog.supportsUsbRead(selected)) {
        Text("${selected.name} USB CAT")
        if (HamlibCatalog.isX6100(selected)) Text("USB port: SERIAL-B (port 2)")
        val usesPortPicker = HamlibCatalog.isIcomUsb(selected) || HamlibCatalog.genericUsb(selected)
        val ports = if (HamlibCatalog.isIcomUsb(selected)) icomPorts else genericPorts
        val selectedPort = CatUsbSelection.resolve(savedUsbPort, ports)
        val selectedUsbName = selectedPort?.key
        if (usesPortPicker) {
            Text("CAT USB serial port")
            val auto = if (HamlibCatalog.isIcomUsb(selected)) "Auto (single device)" else "Auto (single port)"
            val choices = listOf(auto) + ports.map { it.label }
            val currentLabel = if (savedUsbPort == null) auto else selectedPort?.label ?: "Saved CAT port unavailable"
            Choice(currentLabel, choices, enabled = !reading) { label ->
                val choice = ports.getOrNull(choices.indexOf(label) - 1)
                savedUsbPort = choice?.let { CatUsbSelection.Saved(it.key, it.identity) }
                val editor = prefs.edit()
                if (choice == null) editor.remove("cat_port_key_${selected.id}").remove("cat_port_identity_${selected.id}")
                else editor.putString("cat_port_key_${selected.id}", choice.key).putString("cat_port_identity_${selected.id}", choice.identity)
                editor.apply()
            }
            if (HamlibCatalog.isIcomUsb(selected))
                Text("Use CI-V / Port A, matching baud rate and USB DATA input. Disable split on the radio.")
            else Text("Select the CAT port; match the radio's baud rate and configure USB/data audio. Disable split on the radio.")
        }
        if (selected.id == 1035) Text("CAT serial: 8N2; set the same baud rate on the radio.")
        val usbChoiceReady = !usesPortPicker || (if (savedUsbPort == null) ports.size == 1 else selectedPort != null)
        if (HamlibCatalog.isThd74(selected)) Text("Select Band B, VFO and USB mode on the TH-D74. Hamlib 4.7.2 specifies 9600 Bd.")
        val resultLine = readback.lineSequence().firstOrNull().orEmpty()
        Text(when {
            live && Regex("^[1-9][0-9]* Hz /").containsMatchIn(liveReadback) -> "Status: Connected"
            live -> "Status: Connecting…"
            reading -> "Status: Reading…"
            resultLine.matches(Regex("[1-9][0-9]* Hz / .+ / [0-9]+ Hz")) -> "Status: Read successful (not continuously connected)"
            resultLine.matches(Regex("[1-9][0-9]* Hz / MODE ERROR.*")) -> "Status: Frequency read; mode unavailable"
            readback.isEmpty() -> "Status: Not tested"
            else -> "Status: Read failed"
        })
        if (!usbAllowed) Text("Select None (Audio / VOX) above and stop TX before testing.")
        if (verboseInfo) {
            Row { Switch(dtr, { dtr = it }, enabled = !reading); Text("DTR") }
            Row { Switch(rts, { rts = it }, enabled = !reading); Text("RTS") }
            Choice("$timeout ms", listOf("300 ms", "1000 ms", "2000 ms", "5000 ms"), enabled = !reading) { timeout = it.substringBefore(" ").toInt() }
        }
        fun startRead(direct: Boolean) {
            val model = selected
            val speed = baud
            val useDtr = if (verboseInfo) dtr else defaultDtr
            val useRts = if (verboseInfo) rts else false
            val writeTimeout = if (verboseInfo) timeout else 2000
            readback = ""
            setReading(true)
            scope.launch {
                try {
                    readback = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { HamlibUsbRead.read(context.applicationContext, model, speed, useDtr, useRts, writeTimeout, direct, usbDeviceName = selectedUsbName, usbPortIdentity = selectedPort?.identity) }.getOrElse { it.message ?: "USB read failed" }
                    }
                } finally { setReading(false) }
            }
        }
        if (!usbChoiceReady && !live) Text("Connect or select the CAT USB serial port.", color = MaterialTheme.colorScheme.error)
        if (live) {
            Button(onClick = onDisconnect) { Text("Disconnect Hamlib") }
            if (liveReadback.isNotBlank()) Text(liveReadback.lineSequence().first())
        } else {
            Button(enabled = usbAllowed && !reading && usbChoiceReady, onClick = {
                readback = ""
                onConnect(HamlibLiveRequest(selected, baud, if (verboseInfo) dtr else defaultDtr,
                    if (verboseInfo) rts else false, if (verboseInfo) timeout else 2000, selectedUsbName, pttLeadMs, selectedPort?.identity))
            }) { Text("Connect Hamlib") }
            OutlinedButton(enabled = usbAllowed && !reading && usbChoiceReady, onClick = { startRead(false) }) { Text("Read frequency and mode") }
            if (liveReadback.isNotBlank()) Text(liveReadback.lineSequence().first())
        }
        if (verboseInfo && HamlibCatalog.isThd74(selected)) {
            OutlinedButton(enabled = usbAllowed && !reading, onClick = { startRead(true) }) { Text("Test CAT without Hamlib") }
        }
        if (readback.isNotEmpty()) {
            Text(if (verboseInfo || !resultLine.startsWith("ERROR")) resultLine else "CAT read failed. Enable Verbose Info for details.")
            val diagnostics = readback.substringAfter("\n\n", "")
            if (verboseInfo && diagnostics.isNotBlank()) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CAT diagnostics", readback))
                }) { Text("Copy diagnostics") }
                Text("CAT diagnostics", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(diagnostics, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    Text(when {
        HamlibCatalog.supportsPtt(selected) -> "WSPR TX via confirmed Hamlib CAT PTT (beta)."
        HamlibCatalog.supportsUsbRead(selected) -> "Hamlib RX only: no compatible CAT PTT or WSPR TX range."
        else -> "This model does not use a supported USB serial CAT connection."
    })
}

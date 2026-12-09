package de.dd0ul.wspr

import android.content.Context
import android.os.SystemClock
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale

@Composable internal fun PrivacyLink(ui: UiText) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(ui(R.string.demo_privacy)) }
    if (open) {
        val html = remember(context) { context.assets.open("privacy.html").bufferedReader().use { it.readText() } }
        AlertDialog(onDismissRequest = { open = false }, title = { Text(ui(R.string.demo_privacy)) },
            text = {
                AndroidView(factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.blockNetworkLoads = true
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                        }
                        loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                    }
                }, modifier = Modifier.fillMaxWidth().height(440.dp),
                    onRelease = { it.destroy() }, update = {})
            }, confirmButton = { TextButton(onClick = { open = false }) { Text(ui(R.string.demo_close)) } })
    }
}

@Composable internal fun DemoScreen(foreground: Boolean, speaker: DemoSpeaker, onLive: () -> Unit) {
    val context = LocalContext.current
    val system = LocalConfiguration.current.locales[0]?.language ?: "en"
    val prefs = remember(context) { context.getSharedPreferences("wspr_ui", Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(prefs.getString("language", "system") ?: "system") }
    val ui = remember(context, language, system) {
        val effective = (if (language == "system") system else language).takeIf { it in listOf("en","de","fr") } ?: "en"
        UiText(context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(effective))
        }))
    }
    val pager = rememberPagerState(initialPage = 1, pageCount = { 3 })
    val scope = rememberCoroutineScope()
    var replay by remember { mutableIntStateOf(0) }
    var completedReplay by remember { mutableIntStateOf(-1) }
    var rxProgress by remember { mutableFloatStateOf(0f) }
    var decoding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<FloatArray>()) }
    var spots by remember { mutableStateOf(emptyList<WsprRxDecoder.Spot>()) }
    var txBusy by remember { mutableStateOf(false) }
    var txProgress by remember { mutableFloatStateOf(0f) }
    var txDone by remember { mutableStateOf(false) }
    var txError by remember { mutableStateOf(false) }
    var txRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(foreground, replay, pager.currentPage) {
        if (!foreground || pager.currentPage != 1 || completedReplay == replay) return@LaunchedEffect
        busy = true; failed = false; rows = emptyList(); spots = emptyList(); rxProgress = 0f
        try {
            val allRows = withContext(Dispatchers.Default) {
                val job = currentCoroutineContext()
                DemoSignal.waterfall { !job.isActive }
            }
            val started = SystemClock.elapsedRealtime()
            while (true) {
                val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtMost(DemoSignal.RX_PREVIEW_MS)
                rxProgress = elapsed.toFloat() / DemoSignal.RX_PREVIEW_MS
                rows = allRows.take(DemoSignal.visibleRows(elapsed, allRows.size))
                if (elapsed >= DemoSignal.RX_PREVIEW_MS) break
                delay(80)
            }
            decoding = true
            spots = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()
                val (re, im) = DemoSignal.iq { !job.isActive }
                val exe = File(context.applicationInfo.nativeLibraryDir, "libwsprd.so")
                WsprNative.decode(exe, context.cacheDir, 0L, DemoSignal.CENTER, re, im) { !job.isActive }
            }
            failed = spots.none { it.call == "DD0UL" && it.grid == "JN58" && it.dbm == 37 }
            completedReplay = replay
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true; completedReplay = replay }
        finally { busy = false; decoding = false }
    }
    LaunchedEffect(foreground, txRequest, pager.currentPage) {
        if (!foreground || txRequest == 0 || pager.currentPage != 0) return@LaunchedEffect
        txBusy = true; txError = false; txDone = false; txProgress = 0f
        try {
            speaker.play { txProgress = it }
            txDone = true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { txError = true }
        finally { speaker.stop(); txBusy = false; txRequest = 0 }
    }
    DisposableEffect(speaker) { onDispose { speaker.stop() } }
    Scaffold(topBar = {
        Surface(color = Color(0xFFFFC45B), contentColor = Color(0xFF241700)) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(ui(R.string.demo_title).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(ui(R.string.demo_banner), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp)) {
                listOf("TX", "RX", "⚙").forEachIndexed { index, label ->
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (pager.currentPage == index) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                            contentColor = if (pager.currentPage == index) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)) { Text(label) }
                }
            }
        }
    }) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().padding(padding),
            verticalAlignment = androidx.compose.ui.Alignment.Top) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("WSPR for Android", style = MaterialTheme.typography.headlineSmall)
                Text(ui(R.string.wspr_version), style = MaterialTheme.typography.labelMedium)
                Text(ui(R.string.demo_description))
                HorizontalDivider()
                when (page) {
                    0 -> {
                        Text(DemoSignal.MESSAGE, style = MaterialTheme.typography.titleLarge)
                        Text(ui(R.string.demo_tx_duration))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { txRequest++ }, enabled = !txBusy) { Text(ui(R.string.demo_generate)) }
                            OutlinedButton(onClick = { speaker.stop(); txRequest = 0 }, enabled = txBusy) { Text(ui(R.string.wspr_stop)) }
                        }
                        if (txBusy) {
                            LinearProgressIndicator(progress = { txProgress }, modifier = Modifier.fillMaxWidth())
                            Text(ui(R.string.demo_elapsed, (txProgress * 120).toInt(), 120))
                        }
                        if (txDone) Text(ui(R.string.demo_tx_done))
                        if (txError) Text(ui(R.string.demo_speaker_error), color = MaterialTheme.colorScheme.error)
                        Text(ui(R.string.demo_reports), style = MaterialTheme.typography.titleMedium)
                        Text("EXAMPLE · JO31 · 14.097100 MHz · −18 dB · 450 km")
                        Text("EXAMPLE · IO91 · 14.097100 MHz · −24 dB · 950 km")
                    }
                    1 -> {
                        Text(ui(R.string.demo_rx), style = MaterialTheme.typography.titleMedium)
                        Text(ui(R.string.demo_rx_speed), fontWeight = FontWeight.Bold)
                        Button(onClick = { replay++ }, enabled = !busy) { Text(ui(R.string.demo_replay)) }
                        if (busy) {
                            if (decoding || rxProgress == 0f) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(progress = { rxProgress }, modifier = Modifier.fillMaxWidth())
                            if (decoding) Text(ui(R.string.wspr_rx_decoding))
                            else Text(ui(R.string.demo_elapsed, (rxProgress * 120).toInt(), 120))
                        }
                        Waterfall(rows, DemoSignal.CENTER, 0f, -100f)
                        Text(ui(R.string.wspr_rx_spots), style = MaterialTheme.typography.titleMedium)
                        if (failed) Text(ui(R.string.demo_error), color = MaterialTheme.colorScheme.error)
                        for (spot in spots) {
                            Text("${spot.call}  ${spot.grid}  ${spot.dbm} dBm", color = MaterialTheme.colorScheme.primary)
                            Text(String.format(Locale.ROOT, "%.1f Hz · %.6f MHz · SNR %.1f dB",
                                spot.hz, (DemoSignal.DIAL + spot.hz)/1e6, spot.snrDb ?: Double.NaN))
                        }
                    }
                    2 -> {
                        Text(ui(R.string.wspr_settings), style = MaterialTheme.typography.titleLarge)
                        Row { listOf("en" to "EN", "de" to "DE", "fr" to "FR").forEach { (code, label) ->
                            TextButton(onClick = { language = code; prefs.edit().putString("language", code).apply() }) { Text(label) }
                        } }
                        OutlinedButton(onClick = { speaker.stop(); onLive() }, modifier = Modifier.fillMaxWidth()) { Text(ui(R.string.demo_exit)) }
                        PrivacyLink(ui)
                    }
                }
            }
        }
    }
}

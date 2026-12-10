package de.dd0ul.wspr

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale

@Composable internal fun PrivacyLink(ui: UiText) {
    val context = LocalContext.current
    TextButton(onClick = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://michaelrenner.github.io/WSPR-Android/privacy.html"))) }
    }) { Text(ui(R.string.demo_privacy)) }
}

@Composable internal fun DemoScreen(foreground: Boolean, onLive: () -> Unit) {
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
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<FloatArray>()) }
    var spots by remember { mutableStateOf(emptyList<WsprRxDecoder.Spot>()) }
    var txBusy by remember { mutableStateOf(false) }
    var txSamples by remember { mutableIntStateOf(0) }
    var txError by remember { mutableStateOf(false) }
    var txRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(foreground, replay) {
        if (!foreground || rows.isNotEmpty() && spots.isNotEmpty() && replay == 0) return@LaunchedEffect
        busy = true; failed = false; rows = emptyList(); spots = emptyList()
        try {
            rows = withContext(Dispatchers.Default) {
                val job = currentCoroutineContext()
                DemoSignal.waterfall { !job.isActive }
            }
            spots = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()
                val (re, im) = DemoSignal.iq { !job.isActive }
                val exe = File(context.applicationInfo.nativeLibraryDir, "libwsprd.so")
                WsprNative.decode(exe, context.cacheDir, 0L, DemoSignal.CENTER, re, im) { !job.isActive }
            }
            failed = spots.none { it.call == "DD0UL" && it.grid == "JN58" && it.dbm == 37 }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { busy = false }
    }
    LaunchedEffect(foreground, txRequest) {
        if (!foreground || txRequest == 0 || txSamples != 0) return@LaunchedEffect
        txBusy = true; txError = false
        try {
            txSamples = withContext(Dispatchers.Default) {
                val job = currentCoroutineContext()
                WsprAudio.pcm(WsprEncoder.encode(DemoSignal.MESSAGE), DemoSignal.CENTER) { !job.isActive }.size
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { txError = true }
        finally { txBusy = false }
    }
    Scaffold(topBar = {
        Surface(color = androidx.compose.ui.graphics.Color(0xFFB45309)) {
            Text(ui(R.string.demo_title), color = androidx.compose.ui.graphics.Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
                Text(ui(R.string.demo_description))
                HorizontalDivider()
                when (page) {
                    0 -> {
                        Text(DemoSignal.MESSAGE, style = MaterialTheme.typography.titleLarge)
                        Button(onClick = { txSamples = 0; txRequest++ }, enabled = !txBusy) { Text(ui(R.string.demo_generate)) }
                        if (txBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (txError) Text(ui(R.string.demo_error), color = MaterialTheme.colorScheme.error)
                        if (txSamples > 0) Text(ui(R.string.demo_pcm, txSamples, txSamples.toDouble()/WsprAudio.RATE))
                        Text(ui(R.string.demo_reports), style = MaterialTheme.typography.titleMedium)
                        Text("EXAMPLE · JO31 · 14.097100 MHz · −18 dB · 450 km")
                        Text("EXAMPLE · IO91 · 14.097100 MHz · −24 dB · 950 km")
                    }
                    1 -> {
                        Text(ui(R.string.demo_rx), style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { replay++ }, enabled = !busy) { Text(ui(R.string.demo_replay)) }
                        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                        OutlinedButton(onClick = onLive, modifier = Modifier.fillMaxWidth()) { Text(ui(R.string.demo_exit)) }
                        PrivacyLink(ui)
                    }
                }
            }
        }
    }
}

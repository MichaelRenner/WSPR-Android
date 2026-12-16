package de.dd0ul.wspr

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay

@Composable internal fun StartupSplash(show: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("wspr_splash", Context.MODE_PRIVATE) }
    var visible by rememberSaveable { mutableStateOf(show) }
    val language = LocalConfiguration.current.locales[0]?.language ?: "en"
    val description = when (language) {
        "de" -> "WSPR-Signale erzeugen und dekodieren, Funkgeräte steuern und die Ausbreitung von Funksignalen untersuchen."
        "fr" -> "Générez et décodez les signaux WSPR, pilotez votre émetteur-récepteur et étudiez la propagation radio."
        else -> "Generate and decode WSPR signals, control compatible radios and explore radio propagation."
    }
    LaunchedEffect(visible) {
        if (visible) {
            prefs.edit().putBoolean("seen", true).apply()
            delay(5000)
            visible = false
        }
    }
    if (!visible) { content(); return }
    val logo = remember(context) { context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(256, 256).asImageBitmap() }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(logo, contentDescription = "WSPR", modifier = Modifier.size(120.dp))
            Spacer(Modifier.height(20.dp))
            Text("WSPR for Android", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("v" + (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(16.dp))
            Text(description, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Text("DD0UL Digital Radio Labs", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/MichaelRenner/WSPR-Android"))) }
            }) { Text("github.com/MichaelRenner/WSPR-Android", textAlign = TextAlign.Center) }
        }
    }
}

@Composable internal fun SplashSetting(language: String) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("wspr_splash", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    val label = when (language) {
        "de" -> "Startbildschirm anzeigen"
        "fr" -> "Afficher l’écran de démarrage"
        else -> "Show splash screen at startup"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = enabled, onCheckedChange = { enabled = it; prefs.edit().putBoolean("enabled", it).apply() })
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f))
    }
}

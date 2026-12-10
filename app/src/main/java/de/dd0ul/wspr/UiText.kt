package de.dd0ul.wspr

import android.content.Context

/** App language is independent of Android system-wide language; technical diagnostics are retained. */
internal class UiText(private val context: Context) {
    val language: String get() = context.resources.configuration.locales[0].language
    operator fun invoke(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    fun status(raw: String): String {
        val id = when (raw) {
            "Microphone permission denied" -> R.string.wspr_microphone_denied
            "Idle" -> R.string.wspr_idle
            "Checking input route" -> R.string.wspr_checking_route
            "Receiving" -> R.string.wspr_receiving
            "Selected input unavailable / ambiguous" -> R.string.wspr_input_unavailable
            "48 kHz mono input unavailable" -> R.string.wspr_input_format
            "Audio input initialization failed" -> R.string.wspr_input_init
            "Android rejected selected input" -> R.string.wspr_input_rejected
            "Input route unavailable" -> R.string.wspr_route_unavailable
            "Input route changed" -> R.string.wspr_route_changed
            "Capture failed" -> R.string.wspr_capture_failed
            "Transmitting" -> R.string.wspr_transmitting
            "Stopped" -> R.string.wspr_stopped
            "Ready" -> R.string.wspr_ready
            "Waiting for next TX slot" -> R.string.wspr_waiting_tx
            "TX complete" -> R.string.wspr_tx_complete
            "Check failed." -> R.string.wspr_failed_check
            "Android default" -> R.string.wspr_android_default
            "Invalid power" -> R.string.wspr_invalid_power
            else -> null
        }
        if (id != null) return invoke(id)
        if (raw.startsWith("Audio read failed (") && raw.endsWith(")"))
            return invoke(R.string.wspr_read_failed, raw.substringAfter("(").substringBeforeLast(")"))
        return raw
    }
}

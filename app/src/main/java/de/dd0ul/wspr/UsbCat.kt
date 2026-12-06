package de.dd0ul.wspr

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.*
import java.io.IOException
import java.util.concurrent.Executors

internal class UsbCat(private val context: Context) {
    private val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val permission = context.packageName + ".CAT_USB_PERMISSION"
    @Volatile private var generation = 0
    private var waiting: UsbSerialPort? = null
    private val prefs = context.getSharedPreferences("usb_cat", Context.MODE_PRIVATE)
    var radio by mutableStateOf(CatRadio.entries.firstOrNull { it.name == prefs.getString("radio", null) } ?: CatRadio.FTX1)
        private set
    var baud by mutableIntStateOf(prefs.getInt("baud", radio.baud))
        private set
    var active by mutableStateOf(false)
        private set
    var status by mutableIntStateOf(R.string.cat_idle)
        private set
    var frequency by mutableStateOf<Long?>(null)
        private set
    var detail by mutableStateOf("")
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val port = waiting ?: return
            if (intent.action != permission || intent.getIntExtra("session", -1) != generation) return
            waiting = null
            if (usb.hasPermission(port.driver.device)) start(port) else stop(R.string.cat_denied)
        }
    }

    init {
        ContextCompat.registerReceiver(context, receiver, IntentFilter(permission), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun select(next: CatRadio, speed: Int) {
        stop()
        radio = next
        baud = speed
        prefs.edit().putString("radio", next.name).putInt("baud", speed).apply()
    }

    private fun port(device: UsbDevice): UsbSerialPort? {
        val driver = when (radio) {
            CatRadio.TS480 -> UsbSerialProber.getDefaultProber().probeDevice(device)
                ?.takeIf { it.ports.size == 1 } ?: return null
            CatRadio.FTX1 -> if (device.vendorId == 0x10c4 && device.interfaceCount == 2)
                Cp21xxSerialDriver(device) else return null
            CatRadio.X6100 -> if (device.vendorId == 0x1a86 && CdcAcmSerialDriver.probe(device))
                CdcAcmSerialDriver(device) else return null
        }
        return driver.ports.getOrNull(radio.port)
    }

    fun connect() {
        stop()
        try {
            val candidates = usb.deviceList.values.mapNotNull(::port)
            if (candidates.size != 1) {
                status = if (candidates.isEmpty()) R.string.cat_missing else R.string.cat_multiple
                return
            }
            val port = candidates.single()
            active = true
            if (usb.hasPermission(port.driver.device)) start(port) else {
                status = R.string.cat_permission
                waiting = port
                val reply = Intent(permission).setPackage(context.packageName).putExtra("session", generation)
                usb.requestPermission(port.driver.device, PendingIntent.getBroadcast(context, generation, reply,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT))
            }
        } catch (e: Exception) { stop(R.string.cat_error); detail = e.localizedMessage.orEmpty() }
    }

    private fun start(port: UsbSerialPort) {
        val session = generation
        val model = radio
        val speed = baud
        status = R.string.cat_wait
        worker.execute {
            try {
                if (session != generation) return@execute
                val connection = usb.openDevice(port.driver.device) ?: throw IOException("USB open")
                try {
                    port.open(connection)
                    val stopBits = if (model == CatRadio.TS480 && speed == 4800)
                        UsbSerialPort.STOPBITS_2 else UsbSerialPort.STOPBITS_1
                    port.setParameters(speed, 8, stopBits, UsbSerialPort.PARITY_NONE)
                    if (model == CatRadio.TS480) {
                        if (UsbSerialPort.FlowControl.RTS_CTS in port.supportedFlowControl)
                            port.flowControl = UsbSerialPort.FlowControl.RTS_CTS
                        else port.setRTS(true)
                    }
                    val chunk = ByteArray(256)
                    var misses = 0
                    while (session == generation) {
                        port.write(model.query, 300)
                        var data = byteArrayOf()
                        var hz: Long? = null
                        val deadline = SystemClock.elapsedRealtime() + 450
                        while (session == generation && hz == null && SystemClock.elapsedRealtime() < deadline) {
                            val count = port.read(chunk, 100)
                            if (count > 0) {
                                data = data.takeLast(64).toByteArray() + chunk.copyOf(count)
                                hz = model.frequency(data)
                            }
                        }
                        val value = hz
                        misses = if (value == null) misses + 1 else 0
                        if (misses >= 4) {
                            main.post { if (session == generation) stop(R.string.cat_timeout) }
                            break
                        }
                        main.post { if (session == generation) { frequency = value; status = R.string.cat_wait } }
                        Thread.sleep(250)
                    }
                } finally {
                    try { if (port.isOpen) port.close() } finally { connection.close() }
                }
            } catch (e: Exception) {
                main.post { if (session == generation) { stop(R.string.cat_error); detail = e.localizedMessage.orEmpty() } }
            }
        }
    }

    fun stop(reason: Int = R.string.cat_idle) {
        generation++
        waiting = null
        active = false
        frequency = null
        detail = ""
        status = reason
    }

    fun close() {
        stop()
        context.unregisterReceiver(receiver)
        worker.shutdown()
    }
}

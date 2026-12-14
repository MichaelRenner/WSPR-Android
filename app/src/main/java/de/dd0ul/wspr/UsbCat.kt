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
    var handheldUsb by mutableStateOf(false); private set
    var detail by mutableStateOf("")
        private set

    private val pendingDial = java.util.concurrent.atomic.AtomicReference<Dial?>(null)
    val power = PowerExchange()
    var tuning by mutableStateOf(false)
        private set
    var tuneFailed by mutableStateOf(false)
        private set

    fun tune(dial: Dial) {
        if (!active || frequency == null || tuning || wanted != null || releaseWarning) return
        tuning = true
        tuneFailed = false
        pendingDial.set(dial)
    }

    var pttEnabled by mutableStateOf(false)
    @Volatile private var wanted: Any? = null
    @Volatile private var acknowledged: Any? = null
    var releaseWarning by mutableStateOf(false)
        private set

    fun requestPtt(): Any {
        check(pttEnabled && radio in setOf(CatRadio.FTX1, CatRadio.X6100) && active && frequency != null) { "USB CAT PTT unavailable" }
        return Any().also { wanted = it }
    }

    fun isKeyed(token: Any) = acknowledged === token && wanted === token
    fun releasePtt() { wanted = null }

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
        if (next != radio) pttEnabled = false
        radio = next
        baud = speed
        prefs.edit().putString("radio", next.name).putInt("baud", speed).apply()
    }

    private fun port(device: UsbDevice): UsbSerialPort? {
        val driver = when (radio) {
            CatRadio.THD74, CatRadio.THD75 -> {
                // Both are native USB CDC devices. D75 PID may vary; verify model by CAT ID before tuning.
                if (device.vendorId != 0x2166 || !CdcAcmSerialDriver.probe(device)) return null
                val name = device.productName.orEmpty()
                if (name.contains("TH-D74", ignoreCase = true) && radio != CatRadio.THD74 ||
                    name.contains("TH-D75", ignoreCase = true) && radio != CatRadio.THD75) return null
                CdcAcmSerialDriver(device).takeIf { it.ports.size == 1 } ?: return null
            }
            CatRadio.IC705 -> if (device.vendorId == 0x0c26 || device.vendorId == 0x10c4) UsbSerialProber.getDefaultProber().probeDevice(device) ?: return null else return null
            CatRadio.IC706, CatRadio.IC706MKII, CatRadio.IC706MKIIG, CatRadio.FT897, CatRadio.TS480 -> UsbSerialProber.getDefaultProber().probeDevice(device)
                ?.takeIf { it.ports.size == 1 } ?: return null
            CatRadio.FTX1 -> if (device.vendorId == 0x10c4 && device.interfaceCount == 2)
                Cp21xxSerialDriver(device) else return null
            CatRadio.X6100 -> if (device.vendorId == 0x1a86 && CdcAcmSerialDriver.probe(device))
                CdcAcmSerialDriver(device) else return null
        }
        return driver.ports.getOrNull(radio.port)
    }

    fun connect() {
        releaseWarning = false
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
                    val stopBits = if (model == CatRadio.FT897 || (model == CatRadio.TS480 && speed == 4800))
                        UsbSerialPort.STOPBITS_2 else UsbSerialPort.STOPBITS_1
                    port.setParameters(speed, 8, stopBits, UsbSerialPort.PARITY_NONE)
                    if (model == CatRadio.TS480) {
                        if (UsbSerialPort.FlowControl.RTS_CTS in port.supportedFlowControl)
                            port.flowControl = UsbSerialPort.FlowControl.RTS_CTS
                        else port.setRTS(true)
                    }
                    if (model.handheld) {
                        runHandheld(port, model, session)
                        return@execute
                    }
                    fun writeCat(command: String) = port.write(command.toByteArray(Charsets.US_ASCII), 150)
                    fun txState(): Int? {
                        writeCat("TX;")
                        val input = ByteArray(128)
                        var text = ""
                        val end = SystemClock.elapsedRealtime() + 180
                        while (SystemClock.elapsedRealtime() < end) {
                            val n = port.read(input, 40)
                            text = text.takeLast(16) + String(input, 0, n, Charsets.US_ASCII)
                            FtxPtt.parse(text)?.let { return it }
                        }
                        return null
                    }
                    // Consume each CI-V transaction separately; a set acknowledgement is not
                    // sufficient to establish actual TX/RX state.
                    val civTrace = java.util.ArrayDeque<String>()
                    fun hex(bytes: ByteArray) = bytes.joinToString(" ") { "%02X".format(it.toInt() and 255) }
                    fun trace(line: String) {
                        if (civTrace.size >= 12) civTrace.removeFirst()
                        civTrace.addLast(line)
                    }
                    fun readX6100(payload: IntArray, accept: (ByteArray) -> Boolean): ByteArray? {
                        val frame = X6100Ptt.frame(*payload)
                        trace("TX ${hex(frame)}")
                        port.write(frame, 150)
                        val chunk = ByteArray(128)
                        var data = byteArrayOf()
                        val end = SystemClock.elapsedRealtime() + 350
                        while (SystemClock.elapsedRealtime() < end) {
                            val n = port.read(chunk, 35)
                            if (n > 0) {
                                trace("RX ${hex(chunk.copyOf(n))}")
                                data = data.takeLast(128).toByteArray() + chunk.copyOf(n)
                                if (X6100Ptt.replies(data).any { it == listOf(0xfa) })
                                    throw IOException("X6100 CI-V command rejected")
                                if (accept(data)) return data
                            }
                        }
                        trace("Timeout")
                        return null
                    }
                    fun x6100State(): Int? =
                        readX6100(intArrayOf(0x1c, 0)) { X6100Ptt.state(it) != null }?.let(X6100Ptt::state)
                    val ptt: VerifiedPtt = if (model == CatRadio.X6100)
                        VerifiedPtt({ tx ->
                            if (readX6100(intArrayOf(0x1c, 0, if (tx) 1 else 0)) { X6100Ptt.ack(it, tx) } == null)
                                throw IOException("X6100 PTT acknowledgement missing")
                        }, ::x6100State, "X6100", beforeKey = {
                            val mode = readX6100(intArrayOf(0x26, 0)) { X6100Ptt.digitalUsb(it) != null }
                            if (mode == null || X6100Ptt.digitalUsb(mode) != true)
                                throw IOException("X6100: select U-DIG before TX")
                        }, txConfirmAttempts = 5, beforeConfirm = { attempt ->
                            Thread.sleep(if (attempt == 0) 300L else 200L)
                        })
                    else FtxPtt(::writeCat, ::txState)
                    var owner: Any? = null
                    try {
                        val chunk = ByteArray(256)
                        var misses = 0
                        while (session == generation) {
                            val request = wanted
                            if (ptt.held && (request == null || owner !== request)) {
                                ptt.release()
                                acknowledged = null
                                owner = null
                            }
                            if (request != null && request !== owner) {
                                if (ptt.key { session == generation && wanted === request }) {
                                    acknowledged = request
                                    owner = request
                                }
                                continue
                            }
                            // Some rigs do not answer frequency queries while transmitting.
                            // Keep the CAT link and PTT state under supervision instead.
                            if (model == CatRadio.X6100 && ptt.held) {
                                var confirmedTx = false
                                for (attempt in 1..3) {
                                    if (session != generation || wanted !== request) break
                                    when (x6100State()) {
                                        0 -> throw IOException("X6100: radio returned to RX")
                                        1 -> { confirmedTx = true; break }
                                        else -> {
                                            trace("TX status timeout ($attempt/3)")
                                            if (attempt < 3) {
                                                val retryAt = SystemClock.elapsedRealtime() + 500
                                                while (session == generation && wanted === request &&
                                                    SystemClock.elapsedRealtime() < retryAt) Thread.sleep(15)
                                            }
                                        }
                                    }
                                }
                                if (session != generation || wanted !== request) continue
                                if (!confirmedTx) throw IOException("X6100: TX state unconfirmed after 3 queries")
                                val next = SystemClock.elapsedRealtime() + 1500
                                while (session == generation && wanted === request && SystemClock.elapsedRealtime() < next)
                                    Thread.sleep(15)
                                continue
                            }
                            val dial = pendingDial.getAndSet(null)
                            if (dial != null && wanted == null && !ptt.held) {
                                val tuner = DialTuner({ bytes ->
                                    if (session != generation) throw IOException("CAT disconnected")
                                    port.write(bytes, 300)
                                }) { accept ->
                                    val end = SystemClock.elapsedRealtime() + 700
                                    var data = byteArrayOf()
                                    var accepted = false
                                    while (!accepted && session == generation && SystemClock.elapsedRealtime() < end) {
                                        val n = port.read(chunk, 75)
                                        if (n > 0) {
                                            data = data.takeLast(128).toByteArray() + chunk.copyOf(n)
                                            accepted = accept(data)
                                        }
                                    }
                                    if (!accepted) throw IOException("CAT readback")
                                }
                                val success = try { tuner.tune(model, dial); true } catch (e: IOException) { false }
                                main.post { if (session == generation) {
                                    tuning = false
                                    tuneFailed = !success
                                    frequency = if (success) dial.hz else null
                                } }
                            }
                            port.write(model.query, 300)
                            var data = byteArrayOf()
                            var hz: Long? = null
                            val deadline = SystemClock.elapsedRealtime() + 450
                            while (session == generation && wanted === request && hz == null && SystemClock.elapsedRealtime() < deadline) {
                                val count = port.read(chunk, 100)
                                if (count > 0) {
                                    data = data.takeLast(64).toByteArray() + chunk.copyOf(count)
                                    hz = model.frequency(data)
                                }
                            }
                            if (wanted !== request) continue
                            val value = hz
                            if (!ptt.held && wanted == null) power.take()?.let { req ->
                                val result = runCatching {
                                    check(value != null && req.dial == value && session == generation && power.isCurrent(req))
                                    fun readPc(): RfPower.Pc {
                                        writeCat("PC;")
                                        val end = SystemClock.elapsedRealtime() + 700
                                        var text = ""
                                        while (session == generation && power.isCurrent(req) && SystemClock.elapsedRealtime() < end) {
                                            val n = port.read(chunk, 75)
                                            text = text.takeLast(128) + String(chunk, 0, n, Charsets.US_ASCII)
                                            RfPower.parsePc(model, text)?.let { return it }
                                        }
                                        throw IOException("RF power readback unavailable")
                                    }
                                    var pc = readPc()
                                    req.dbm?.let { dbm ->
                                        val receiving = if (model == CatRadio.FTX1) txState() == 0
                                            else model == CatRadio.TS480 && RfPower.kenwoodReceiving(data.toString(Charsets.US_ASCII))
                                        check(receiving && wanted == null && session == generation && power.isCurrent(req))
                                        val command = RfPower.pcSet(model, pc, dbm)
                                        val expected = kotlin.math.round(RfPower.milliwatts(dbm) / 1000.0).toInt()
                                        val amp = pc.amplifier
                                        writeCat(command)
                                        pc = readPc()
                                        check(pc.watts == expected && pc.amplifier == amp) { "RF power readback mismatch" }
                                    }
                                    PowerReading(req.dial, pc.watts * 1000)
                                }.getOrNull()
                                main.post { if (session == generation) power.finish(req, result) }
                            }
                            misses = if (value == null) misses + 1 else 0
                            if (misses >= 4) {
                                main.post { if (session == generation) stop(R.string.cat_timeout) }
                                break
                            }
                            main.post { if (session == generation) { frequency = value; status = R.string.cat_wait } }
                            val next = SystemClock.elapsedRealtime() + 250
                            while (session == generation && wanted === request && SystemClock.elapsedRealtime() < next)
                                Thread.sleep(15)
                        }
                    } catch (e: Exception) {
                        if (model == CatRadio.X6100) throw IOException("${e.message}\n${civTrace.joinToString("\n")}", e)
                        throw e
                    } finally {
                        acknowledged = null
                        try { ptt.release() } catch (e: IOException) {
                            main.post { releaseWarning = true }
                            throw e
                        }
                    }
                } finally {
                    try { if (port.isOpen) port.close() } finally { connection.close() }
                }
            } catch (e: Exception) {
                main.post { if (session == generation) { stop(R.string.cat_error); detail = e.localizedMessage.orEmpty() } }
            }
        }
    }

    /** Separate receive-only worker path: never invokes the generic PTT or CI-V machinery. */
    private fun runHandheld(port: UsbSerialPort, model: CatRadio, session: Int) {
        if (UsbSerialPort.ControlLine.DTR in port.supportedControlLines) port.setDTR(true)
        val chunk = ByteArray(256)
        val cat = HandheldCat(model) { command ->
            if (session != generation) throw IOException("CAT disconnected")
            port.write((command + "\r").toByteArray(Charsets.US_ASCII), 300)
            val deadline = SystemClock.elapsedRealtime() + 1000
            val line = StringBuilder()
            var response: String? = null
            val prefix = command.substringBefore(' ') + " "
            while (session == generation && response == null && SystemClock.elapsedRealtime() < deadline) {
                val n = port.read(chunk, 100)
                for (i in 0 until n) {
                    val c = (chunk[i].toInt() and 255).toChar()
                    if (c == '\r') {
                        val value = line.toString()
                        line.clear()
                        if (value == "?" || value == "N" || value == "E") throw IOException("Radio rejected $command")
                        // Ignore echoed queries and unrelated unsolicited traffic.
                        if (value.startsWith(prefix) && value != command || value.startsWith(prefix) &&
                            (command.contains(',') || command.startsWith("FO ") && command.length > 10)) response = value
                    } else if (c != '\n') {
                        if (line.length >= 512) line.clear()
                        line.append(c)
                    }
                }
            }
            response ?: throw IOException("No reply to $command")
        }
        cat.identify()
        var misses = 0
        while (session == generation) {
            pendingDial.getAndSet(null)?.let { dial ->
                val result = runCatching { cat.tune(dial.hz) }
                main.post { if (session == generation) {
                    tuning = false; tuneFailed = result.isFailure
                    if (result.isFailure) detail = result.exceptionOrNull()?.message.orEmpty()
                } }
            }
            val result = runCatching { cat.snapshot() }
            val value = result.getOrNull()
            misses = if (value == null) misses + 1 else 0
            main.post { if (session == generation) {
                frequency = value?.first
                handheldUsb = value?.second == true
                status = if (value == null) R.string.cat_wait else if (handheldUsb) R.string.cat_handheld_ready else R.string.cat_handheld_mode
                if (value == null) detail = result.exceptionOrNull()?.message.orEmpty()
            } }
            if (misses >= 4) throw IOException(result.exceptionOrNull()?.message ?: "Band B timeout")
            val deadline = SystemClock.elapsedRealtime() + 250
            while (session == generation && SystemClock.elapsedRealtime() < deadline) Thread.sleep(25)
        }
    }

    fun stop(reason: Int = R.string.cat_idle) {
        generation++
        pendingDial.set(null)
        power.reset()
        tuning = false
        tuneFailed = false
        releasePtt()
        waiting = null
        active = false
        frequency = null
        handheldUsb = false
        detail = ""
        status = reason
    }

    fun close() {
        stop()
        context.unregisterReceiver(receiver)
        worker.shutdown()
    }
}

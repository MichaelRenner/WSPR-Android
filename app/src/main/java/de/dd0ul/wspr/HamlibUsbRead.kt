package de.dd0ul.wspr

import android.app.PendingIntent
import android.content.*
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.Cp21xxSerialDriver
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import android.hardware.usb.UsbDevice
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Experimental one-shot CAT read. Caller must disable existing CAT first. */
internal object HamlibUsbRead {
    private fun icomDriver(device: UsbDevice) =
        if (device.vendorId !in setOf(0x10c4, 0x0c26)) null
        else UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: if (CdcAcmSerialDriver.probe(device)) CdcAcmSerialDriver(device) else null

    private fun genericDriver(device: UsbDevice) = UsbSerialProber.getDefaultProber().probeDevice(device)
        ?: if (CdcAcmSerialDriver.probe(device)) CdcAcmSerialDriver(device) else null

    // A deviceName is an Android bus address, not a persistent USB identity.
    // Product/interface descriptors and the serial port index allow a unique
    // reconnect match without requiring USB permission to read the serial number.
    private fun identity(device: UsbDevice, portNumber: Int): String = buildString {
        append("${device.vendorId}:${device.productId}:${device.deviceClass}:${device.deviceSubclass}:${device.deviceProtocol}:")
        append(device.manufacturerName.orEmpty()).append(':').append(device.productName.orEmpty()).append(':')
        for (i in 0 until device.interfaceCount) {
            val item = device.getInterface(i)
            append("${item.id},${item.interfaceClass},${item.interfaceSubclass},${item.interfaceProtocol};")
        }
        append("#").append(portNumber)
    }

    fun genericPorts(context: Context): List<CatUsbSelection.Choice> =
        (context.getSystemService(Context.USB_SERVICE) as UsbManager).deviceList.values.sortedBy { it.deviceName }.flatMap { device ->
            genericDriver(device)?.ports.orEmpty().map { port ->
                CatUsbSelection.Choice("${device.deviceName}#${port.portNumber}", "${device.productName ?: "USB serial"} · ${device.deviceName} · port ${port.portNumber + 1}", identity(device, port.portNumber))
            }
        }

    fun icomPorts(context: Context): List<CatUsbSelection.Choice> =
        (context.getSystemService(Context.USB_SERVICE) as UsbManager).deviceList.values
            .sortedBy { it.deviceName }.mapNotNull { device ->
                val port = icomDriver(device)?.ports?.firstOrNull() ?: return@mapNotNull null
                CatUsbSelection.Choice(device.deviceName, "${device.productName ?: "USB serial"} · ${device.deviceName}", identity(device, port.portNumber))
            }

    @Synchronized fun read(context: Context, model: HamlibCatalog.Model, baud: Int, dtr: Boolean = true, rts: Boolean = false, timeout: Int = 2000, direct: Boolean = false, observer: java.util.function.Predicate<String>? = null,
        tune: java.util.function.LongSupplier? = null, tuneResult: java.util.function.Consumer<String>? = null,
        usbDeviceName: String? = null, usbPortIdentity: String? = null): String {
        val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
        require(HamlibCatalog.supportsUsbRead(model))
        val handheld = HamlibCatalog.isThd74(model)
        val candidates = usb.deviceList.values.filter {
            if (handheld) it.vendorId == 0x2166 && CdcAcmSerialDriver.probe(it) &&
                !it.productName.orEmpty().contains("TH-D75", ignoreCase = true)
            else if (HamlibCatalog.isX6100(model)) it.vendorId == 0x1a86 && it.productId == 0x55d2
            else if (HamlibCatalog.isIcomUsb(model)) icomDriver(it) != null
            else if (HamlibCatalog.genericUsb(model)) genericDriver(it) != null
            else it.vendorId == 0x10c4 && it.interfaceCount == 2
        }
        val generic = HamlibCatalog.genericUsb(model)
        val genericKey = if (generic) usbDeviceName ?: genericPorts(context).singleOrNull()?.key else null
        if (generic) check(genericKey != null) { "Select the CAT USB serial port" }
        val device = (if (generic) candidates.singleOrNull { it.deviceName == genericKey?.substringBeforeLast('#') }
        else if (HamlibCatalog.isIcomUsb(model) && usbDeviceName != null)
            candidates.singleOrNull { it.deviceName == usbDeviceName }
        else candidates.singleOrNull()) ?: error("Select exactly one compatible CAT USB device (Icom: CI-V / Port A) for ${model.name} USB device. USB detected: " +
            usb.deviceList.values.joinToString("; ") { "%04x:%04x %s (%d interfaces)".format(it.vendorId, it.productId, it.productName.orEmpty(), it.interfaceCount) }.ifEmpty { "none" })
        if (!usb.hasPermission(device)) {
            val action = context.packageName + ".HAMLIB_USB_PERMISSION"
            val latch = CountDownLatch(1)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) { if (intent.action == action) latch.countDown() }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                usb.requestPermission(device, PendingIntent.getBroadcast(context, 712,
                    Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT))
                check(latch.await(30, TimeUnit.SECONDS) && usb.hasPermission(device)) { "USB permission denied or timed out" }
            } finally { context.unregisterReceiver(receiver) }
        }
        val port = if (handheld) CdcAcmSerialDriver(device).ports.singleOrNull()
            ?: error("Expected one TH-D74 USB CDC port")
        else if (HamlibCatalog.isX6100(model)) CdcAcmSerialDriver(device).ports.getOrNull(1)
            ?: error("Expected second X6100 CDC ACM port")
        else if (HamlibCatalog.isIcomUsb(model)) icomDriver(device)?.ports?.firstOrNull()
            ?: error("Icom CI-V serial port unavailable")
        else if (generic) genericDriver(device)?.ports?.singleOrNull { it.portNumber == genericKey?.substringAfterLast('#')?.toIntOrNull() }
            ?: error("Selected CAT USB serial port unavailable")
        else Cp21xxSerialDriver(device).ports[0]
        if (usbPortIdentity != null)
            check(identity(device, port.portNumber) == usbPortIdentity) { "Selected CAT USB port changed; select it again" }
        val connection = usb.openDevice(device) ?: error("USB open failed")
        val trace = StringBuilder()
        fun record(message: String) = synchronized(trace) { if (trace.length < 12000) trace.append(message.take(500)).append('\n') }
        val dataBits = if (generic) model.dataBits.takeIf { it in 5..8 } ?: 8 else 8
        val stopBits = if (model.id == 1035 || (generic && model.stopBits == 2)) UsbSerialPort.STOPBITS_2 else UsbSerialPort.STOPBITS_1
        val parity = if (generic) when (model.parity) {
            1 -> UsbSerialPort.PARITY_ODD
            2 -> UsbSerialPort.PARITY_EVEN
            3 -> UsbSerialPort.PARITY_MARK
            4 -> UsbSerialPort.PARITY_SPACE
            else -> UsbSerialPort.PARITY_NONE
        } else UsbSerialPort.PARITY_NONE
        record("USB %04x:%04x, %d Bd, %d data bits, parity %d, stop bits %d".format(device.vendorId, device.productId, baud, dataBits, parity, stopBits))
        record("Driver: ${port.driver.javaClass.simpleName}, port ${port.portNumber}")
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            record("Interface ${intf.id}: class=${intf.interfaceClass}, subclass=${intf.interfaceSubclass}")
            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                record("Endpoint ${ep.address}: type=${ep.type}, direction=${ep.direction}, maxPacket=${ep.maxPacketSize}")
            }
        }
        try {
            port.open(connection)
            port.setParameters(baud, dataBits, stopBits, parity)
            if (generic && model.handshake != 0) {
                val flow = if (model.handshake == 2) UsbSerialPort.FlowControl.RTS_CTS else UsbSerialPort.FlowControl.XON_XOFF
                check(flow in port.supportedFlowControl) { "USB serial adapter does not support required CAT flow control" }
                port.setFlowControl(flow)
            }
            if (UsbSerialPort.ControlLine.DTR in port.supportedControlLines) port.setDTR(dtr)
            if ((!generic || model.handshake != 2) && UsbSerialPort.ControlLine.RTS in port.supportedControlLines) port.setRTS(rts)
            record("DTR=$dtr RTS=$rts timeout=$timeout ms")
            if (direct) {
                require(handheld)
                val buf = ByteArray(256)
                fun exchange(command: String): String {
                    record("CAT TX: $command<CR>")
                    port.write((command + "\r").toByteArray(Charsets.US_ASCII), timeout)
                    val reply = StringBuilder()
                    val end = android.os.SystemClock.elapsedRealtime() + timeout
                    while (android.os.SystemClock.elapsedRealtime() < end && !reply.contains("\r")) {
                        val n = port.read(buf, 100)
                        if (n > 0) reply.append(String(buf, 0, n, Charsets.US_ASCII))
                    }
                    record("CAT RX: " + reply.toString().replace("\r", "<CR>"))
                    check(reply.contains("\r")) { "No complete reply to $command" }
                    return reply.toString().substringBefore('\r').trimStart('\n')
                }
                check(exchange("ID") == "ID TH-D74") { "Unexpected radio ID" }
                val fo = exchange("FO 1")
                val hz = HandheldCat.frequency(fo + "\r") ?: error("Invalid Band B frequency record")
                val mode = exchange("MD 1")
                val vfo = exchange("VM 1")
                val modeName = mapOf("0" to "FM", "1" to "DV", "2" to "AM", "3" to "LSB", "4" to "USB", "5" to "CW", "6" to "FMN", "7" to "DR", "8" to "WFM", "9" to "CWR")[mode.removePrefix("MD 1,")] ?: "Unknown ($mode)"
                return "Direct CAT: $hz Hz / $modeName / " + (if (vfo == "VM 1,0") "VFO" else vfo) + "\n\n" + trace.toString()
            }
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 10000
                val done = AtomicBoolean(false)
                fun bytes(data: ByteArray, count: Int): String =
                    data.take(minOf(count, 100)).joinToString("") { b ->
                        val v = b.toInt() and 255
                        when (v) {
                            13 -> "<CR>"
                            10 -> "<LF>"
                            in 32..126 -> v.toChar().toString()
                            else -> "<%02X>".format(v)
                        }
                    }
                val bridge = thread(isDaemon = true) {
                    try {
                        server.accept().use { socket ->
                            record("Hamlib TCP bridge connected")
                            socket.soTimeout = 50
                            val input = socket.getInputStream()
                            val output = socket.getOutputStream()
                            val buf = ByteArray(1024)
                            while (!done.get()) {
                                val n = try { input.read(buf) } catch (_: java.net.SocketTimeoutException) { 0 }
                                if (n < 0) break
                                if (n > 0) {
                                    record("CAT TX: " + bytes(buf, n))
                                    port.write(buf.copyOf(n), timeout)
                                }
                                val count = port.read(buf, 50)
                                if (count > 0) {
                                    record("CAT RX: " + bytes(buf, count))
                                    output.write(buf, 0, count); output.flush()
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (!done.get()) record("Bridge error: " + (e.message ?: e.javaClass.simpleName))
                    }
                }
                val result = try { HamlibCatalog.readUsb(model, "127.0.0.1:${server.localPort}", observer, tune, tuneResult) }
                finally { done.set(true); server.close(); bridge.join((timeout + 1000).toLong()) }
                return result + "\n\n" + synchronized(trace) { trace.toString().trimEnd() }
            }
        } catch (e: Exception) {
            return "USB read failed\n\n" + trace.toString() + "Error: " + (e.message ?: e.javaClass.simpleName)
        } finally {
            try { if (port.isOpen) port.close() } finally { connection.close() }
        }
    }
}

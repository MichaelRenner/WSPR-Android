package de.dd0ul.wspr

import android.app.PendingIntent
import android.content.*
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.Cp21xxSerialDriver
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Experimental one-shot CAT read. Caller must disable existing CAT first. */
internal object HamlibUsbRead {
    @Synchronized fun read(context: Context, model: HamlibCatalog.Model, baud: Int): String {
        val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
        require(HamlibCatalog.supportsUsbRead(model))
        val handheld = HamlibCatalog.isThd74(model)
        val device = usb.deviceList.values.filter {
            if (handheld) it.vendorId == 0x2166 && CdcAcmSerialDriver.probe(it) &&
                !it.productName.orEmpty().contains("TH-D75", ignoreCase = true)
            else it.vendorId == 0x10c4 && it.interfaceCount == 2
        }.singleOrNull() ?: error("Connect exactly one compatible ${model.name} USB device")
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
        else Cp21xxSerialDriver(device).ports[0]
        val connection = usb.openDevice(device) ?: error("USB open failed")
        try {
            port.open(connection)
            port.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 10000
                val done = AtomicBoolean(false)
                val trace = StringBuilder()
                fun record(message: String) = synchronized(trace) {
                    if (trace.length < 2400) trace.append(message.take(200)).append('\n')
                }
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
                record("USB %04x:%04x, %d Bd, 8N1".format(device.vendorId, device.productId, baud))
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
                                    port.write(buf.copyOf(n), 300)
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
                val result = try { HamlibCatalog.readUsb(model, "127.0.0.1:${server.localPort}") }
                finally { done.set(true); server.close(); bridge.join(1500) }
                return result + "\n\n" + synchronized(trace) { trace.toString().trimEnd() }
            }
        } finally {
            try { if (port.isOpen) port.close() } finally { connection.close() }
        }
    }
}

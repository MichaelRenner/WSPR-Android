package de.dd0ul.wspr

import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Extended Hamlib protocol: consume the complete response, including RPRT. */
internal class RigProtocol(host: String, port: Int) : Closeable {
    private val socket = Socket().apply {
        connect(InetSocketAddress(host, port), 1500)
        soTimeout = 700
        tcpNoDelay = true
    }
    private val input = socket.getInputStream()
    private val output = socket.getOutputStream()

    fun command(command: String): Map<String, String> {
        require(!command.contains('\n') && !command.contains('\r'))
        output.write(("+\\" + command + "\n").toByteArray(Charsets.US_ASCII))
        output.flush()
        val result = mutableMapOf<String, String>()
        val deadline = System.nanoTime() + 1_000_000_000L
        repeat(24) {
            val line = StringBuilder()
            while (true) {
                if (System.nanoTime() > deadline) throw IOException("rigctld response timeout")
                val b = input.read()
                if (b < 0) throw IOException("rigctld disconnected")
                if (b == 10) break
                if (line.length >= 512) throw IOException("rigctld response too long")
                if (b != 13) line.append(b.toChar())
            }
            val text = line.toString()
            if (text.startsWith("RPRT ")) {
                if (text != "RPRT 0") throw IOException("rigctld: $text")
                return result
            }
            if (text.contains(": ")) result[text.substringBefore(": ")] = text.substringAfter(": ")
        }
        throw IOException("Incomplete rigctld reply")
    }
    fun frequency(): Long = command("get_freq")["Frequency"]?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 10000.0..1e10 }?.toLong()
        ?: throw IOException("Invalid rigctld frequency")
    fun ptt(): Int = command("get_ptt")["PTT"]?.toIntOrNull()
        ?.takeIf { it in 0..3 } ?: throw IOException("Invalid rigctld PTT")
    fun tune(hz: Long, rxOnly: Boolean = false) {
        if (!rxOnly) {
            command("set_split_vfo 0 VFOA")
            if (command("get_split_vfo")["Split"] != "0") throw IOException("Split still enabled")
        }
        command("set_freq $hz")
        command("set_mode USB 0")
        if (command("get_mode")["Mode"] != "USB") throw IOException("USB mode readback mismatch")
        if (frequency() != hz) throw IOException("Frequency readback mismatch")
    }
    fun setPtt(on: Boolean) {
        command("set_ptt ${if (on) 1 else 0}")
        if ((ptt() != 0) != on) throw IOException("PTT readback mismatch")
    }
    override fun close() = socket.close()
}

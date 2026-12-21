package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RigProtocolTest {
    private fun server(handler: (java.net.Socket) -> Unit, client: (Int) -> Unit) {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            val task = executor.submit { server.accept().use { it.soTimeout = 2000; handler(it) } }
            try { client(server.localPort); task.get(5, TimeUnit.SECONDS) }
            finally { executor.shutdownNow() }
        }
    }
    @Test fun fragmentedResponsesTuneAndPtt() = server({ socket ->
        val reader = socket.getInputStream().bufferedReader()
        val output = socket.getOutputStream()
        val commands = listOf(
            "+\\set_split_vfo 0 VFOA" to "set_split_vfo: 0 VFOA\nRPRT 0\n",
            "+\\get_split_vfo" to "get_split_vfo:\nSplit: 0\nTX VFO: VFOA\nRPRT 0\n",
            "+\\set_freq 14095600" to "set_freq: 14095600\nRPRT 0\n",
            "+\\set_mode USB 0" to "set_mode: USB 0\nRPRT 0\n",
            "+\\get_mode" to "get_mode:\nMode: USB\nPassband: 2400\nRPRT 0\n",
            "+\\get_freq" to "get_freq:\nFrequency: 14095600\nRPRT 0\n",
            "+\\get_ptt" to "get_ptt:\nPTT: 0\nRPRT 0\n",
            "+\\set_ptt 1" to "set_ptt: 1\nRPRT 0\n",
            "+\\get_ptt" to "get_ptt:\nPTT: 1\nRPRT 0\n",
            "+\\set_ptt 0" to "set_ptt: 0\nRPRT 0\n",
            "+\\get_ptt" to "get_ptt:\nPTT: 0\nRPRT 0\n")
        for ((request, reply) in commands) {
            assertEquals(request, reader.readLine())
            // Deliberately split every response across TCP writes.
            for (part in reply.chunked(3)) { output.write(part.toByteArray()); output.flush() }
        }
    }, { port -> RigProtocol("127.0.0.1", port).use { rig ->
        rig.tune(14095600); assertEquals(0, rig.ptt()); rig.setPtt(true); rig.setPtt(false)
    } })
    @Test fun errorsAndMalformedFrequency() {
        for (reply in listOf("get_freq:\nRPRT -1\n", "get_freq:\nFrequency: NaN\nRPRT 0\n", "incomplete\n")) {
            server({ socket ->
                socket.getInputStream().bufferedReader().readLine()
                socket.getOutputStream().write(reply.toByteArray())
            }, { port -> RigProtocol("127.0.0.1", port).use { assertTrue(runCatching { it.frequency() }.isFailure) } })
        }
    }
    @Test fun verifiesRfPowerWithStrictUpperTolerance() {
        for ((predicted, actual) in listOf(5514 to 5000, 5000 to 5514, 5000 to 5513)) {
            server({ socket ->
                val reader = socket.getInputStream().bufferedReader()
                val output = socket.getOutputStream()
                val commands = mutableListOf(
                    "get_freq" to "Frequency: 14095600",
                    "get_mode" to "Mode: USB",
                    "get_ptt" to "PTT: 0",
                    "mW2power 5012 14095600 USB" to "Power [0.0..1.0]: 0.1",
                    "power2mW 0.1 14095600 USB" to "Power mW: $predicted")
                if (predicted <= 5513) commands.addAll(listOf(
                    "get_freq" to "Frequency: 14095600",
                    "get_ptt" to "PTT: 0",
                    "set_level RFPOWER 0.1" to "set_level: 0",
                    "get_level RFPOWER" to "Level: 0.1",
                    "power2mW 0.1 14095600 USB" to "Power mW: $actual"))
                for ((request, reply) in commands) {
                    assertEquals("+\\" + request, reader.readLine())
                    output.write(("$reply\nRPRT 0\n").toByteArray())
                    output.flush()
                }
            }, { port -> RigProtocol("127.0.0.1", port).use { rig ->
                val result = runCatching { rig.rfPower(14095600, 37) }
                if (predicted <= 5513 && actual <= 5513) assertEquals(actual, result.getOrThrow())
                else assertTrue(result.isFailure)
            } })
        }
    }

    @Test fun refusesUnconfirmedPtt() = server({ socket ->
        val input = socket.getInputStream().bufferedReader()
        val output = socket.getOutputStream()
        input.readLine(); output.write("set_ptt: 1\nRPRT 0\n".toByteArray()); output.flush()
        input.readLine(); output.write("get_ptt:\nPTT: 0\nRPRT 0\n".toByteArray()); output.flush()
    }, { port -> RigProtocol("127.0.0.1", port).use { assertTrue(runCatching { it.setPtt(true) }.isFailure) } })
}

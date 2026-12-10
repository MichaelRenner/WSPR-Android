package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*

class HandheldCatTest {
    private val fo = "FO 1,0014095600,0000000000,0,0,4,1,1,0,0,0,0,0,0,08,08,000,0,,0,00"
    @Test fun pollingAndStrictFraming() {
        for (model in listOf(CatRadio.THD74, CatRadio.THD75)) {
            assertTrue(model.rxOnly); assertFalse(model.networkOnly)
            assertEquals(9600, model.baud)
            assertEquals("FO 1\r", model.query.toString(Charsets.US_ASCII))
            assertEquals(14095600L, model.frequency(("FO 1\r" + fo + "\r").toByteArray()))
            assertNull(model.frequency(fo.toByteArray()))
            assertNull(model.frequency((fo.replace("FO 1", "FO 0") + "\r").toByteArray()))
            val commands = mutableListOf<String>()
            val cat = HandheldCat(model) { cmd ->
                commands.add(cmd)
                when (cmd) {
                    "ID" -> if (model == CatRadio.THD74) "ID TH-D74" else "ID TH-D75"
                    "FO 1" -> fo
                    "VM 1" -> "VM 1,0"
                    "MD 1" -> "MD 1,4"
                    else -> error(cmd)
                }
            }
            cat.identify()
            assertEquals(14095600L to true, cat.snapshot())
            assertEquals(listOf("ID","FO 1","VM 1","MD 1"), commands)
        }
    }
    @Test fun explicitTunePreservesRecordAndVerifiesReadback() {
        var current = fo
        val commands = mutableListOf<String>()
        val cat = HandheldCat(CatRadio.THD75) { cmd ->
            commands.add(cmd)
            when {
                cmd == "VM 1" -> "VM 1,0"
                cmd == "FO 1" -> current
                cmd.startsWith("FO 1,") -> cmd.also { current = it }
                cmd == "MD 1,4" || cmd == "MD 1" -> "MD 1,4"
                else -> error(cmd)
            }
        }
        cat.tune(7038600)
        assertEquals(fo.replace("0014095600","0007038600"), current)
        assertFalse(commands.any { it.startsWith("TX") || it.startsWith("BC") })
    }
    @Test fun rejectsWrongIdentity() {
        assertTrue(runCatching { HandheldCat(CatRadio.THD75) { "ID TH-D74" }.identify() }.isFailure)
    }
}

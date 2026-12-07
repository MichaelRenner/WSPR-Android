package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class DialTunerTest {
    private val twoMetres = Dial.all.single { it.band == "2 m" }
    private val twentyMetres = Dial.all.single { it.band == "20 m" }

    @Test fun yaesuSetsMainSimplexAndReadsDial() {
        val sent = mutableListOf<String>()
        val replies = listOf("VS0;", "ST0;", "MD02;", "FA144489000;").iterator()
        DialTuner({ sent.add(it.toString(Charsets.US_ASCII)) }, { accepts ->
            assertTrue(accepts(replies.next().toByteArray()))
        }).tune(CatRadio.FTX1, twoMetres)
        assertEquals(listOf("VS0;", "VS;", "ST0;", "ST;", "FA144489000;", "MD02;", "MD0;", "FA;"), sent)
    }

    @Test fun kenwoodUsesSameVfoForReceiveAndTransmit() {
        val sent = mutableListOf<String>()
        val replies = listOf("FR0;", "FT0;", "MD2;", "IF00014095600     +00000000002000000 ;").iterator()
        DialTuner({ sent.add(it.toString(Charsets.US_ASCII)) }, { accepts ->
            assertFalse(accepts("FT1;".toByteArray()))
            assertTrue(accepts(replies.next().toByteArray()))
        }).tune(CatRadio.TS480, twentyMetres)
        assertEquals(listOf("FR0;", "FR;", "FT0;", "FT;", "FA00014095600;", "MD2;", "MD;", "IF;"), sent)
    }

    @Test fun xieguRequiresAcknowledgementAndBcdFrequencyReadback() {
        val sent = mutableListOf<List<Int>>()
        val ack = listOf(254,254,224,164,251,253)
        val replies = listOf(ack, ack, listOf(254,254,224,164,3,0,0x56,9,0x14,0,253)).iterator()
        DialTuner({ frame -> sent.add(frame.map { it.toInt() and 255 }) }, { accepts ->
            assertFalse(accepts(sent.last().map { it.toByte() }.toByteArray()))
            assertTrue(accepts(replies.next().map { it.toByte() }.toByteArray()))
        }).tune(CatRadio.X6100, twentyMetres)
        assertEquals(listOf(254,254,164,224,15,0,253), sent.first())
        assertEquals(listOf(254,254,164,224,5,0,0x56,9,0x14,0,253), sent[1])
        assertFalse(twoMetres in Dial.forRadio(CatRadio.X6100))
        assertFalse(twoMetres in Dial.forRadio(CatRadio.TS480))
    }
}

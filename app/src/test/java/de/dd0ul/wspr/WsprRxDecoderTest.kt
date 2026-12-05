package de.dd0ul.wspr

import org.junit.Test

class WsprRxDecoderTest {
    @Test fun allMessageTypesAndFec() { WsprRxChecks.protocol() }
    @Test fun twoNoisyPcmSignals() { WsprRxChecks.pcmSlot() }
    @Test fun noiseCarrierAndCancellation() { WsprRxChecks.noiseAndCarrier() }
    @Test fun partialUtcSlotIsSkipped() { WsprRxChecks.partialSlot() }
}

package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class CatUsbSelectionTest {
    private val a = CatUsbSelection.Choice("/dev/bus/usb/001/005", "Port A", "identity-a")
    private val b = CatUsbSelection.Choice("/dev/bus/usb/001/006", "Port B", "identity-b")
    private val saved = CatUsbSelection.Saved(a.key, a.identity)

    @Test fun resolvesExplicitPortNotAuto() {
        assertEquals(a, CatUsbSelection.resolve(saved, listOf(b, a)))
        assertNull(CatUsbSelection.resolve(null, listOf(a)))
        assertNull(CatUsbSelection.resolve(saved, listOf(b)))
    }

    @Test fun reconnectOnlySubstitutesUniqueDescriptorMatch() {
        val moved = a.copy(key = "/dev/bus/usb/001/009")
        val duplicate = a.copy(key = "/dev/bus/usb/001/010")
        assertEquals(moved, CatUsbSelection.resolve(saved, listOf(b, moved)))
        assertNull(CatUsbSelection.resolve(saved, listOf(moved, duplicate)))
        assertNull(CatUsbSelection.resolve(saved, listOf(b.copy(key = a.key))))
    }
}

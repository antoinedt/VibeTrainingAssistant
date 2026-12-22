package com.vibetraining.assistant.bike

import com.vibetraining.assistant.bike.ble.ClickProtocol
import com.vibetraining.assistant.bike.ble.GearShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClickProtocolTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    /** A second-generation message: every button bit set except the pressed ones. */
    private fun v2(pressed: Long): ByteArray {
        var map = 0xFFFFFFFFL and pressed.inv()
        val out = mutableListOf(0x23, 0x08)
        while (map >= 0x80) { out += ((map and 0x7F) or 0x80).toInt(); map = map ushr 7 }
        out += map.toInt()
        return bytes(*out.toIntArray())
    }

    @Test
    fun firstClick() {
        assertEquals(setOf(GearShift.UP), ClickProtocol.heldShifts(bytes(0x37, 0x08, 0x00, 0x10, 0x01)))
        assertEquals(setOf(GearShift.DOWN), ClickProtocol.heldShifts(bytes(0x37, 0x08, 0x01, 0x10, 0x00)))
        assertEquals(emptySet<GearShift>(), ClickProtocol.heldShifts(bytes(0x37, 0x08, 0x01, 0x10, 0x01)))
    }

    @Test
    fun secondClickSendsABitmap() {
        // Nothing pressed, as the hardware sends it.
        assertEquals(emptySet<GearShift>(), ClickProtocol.heldShifts(bytes(0x23, 0x08, 0xFF, 0xFF, 0xFF, 0xFF, 0x0F)))
        assertEquals(setOf(GearShift.UP), ClickProtocol.heldShifts(v2(0x1000)))
        assertEquals(setOf(GearShift.DOWN), ClickProtocol.heldShifts(v2(0x0100)))
        assertEquals(setOf(GearShift.DOWN), ClickProtocol.heldShifts(v2(0x0020)))
        assertEquals(emptySet<GearShift>(), ClickProtocol.heldShifts(v2(0x0010)))
    }

    @Test
    fun otherMessagesAreNotButtons() {
        assertNull(ClickProtocol.heldShifts(bytes(0x15)))
        assertNull(ClickProtocol.heldShifts(bytes(0x19, 0x10, 0x64)))
        assertNull(ClickProtocol.heldShifts(bytes(0x19, 0x08, 0x00)))
        assertNull(ClickProtocol.heldShifts(bytes()))
        assertNull(ClickProtocol.heldShifts(bytes(0x23, 0x08, 0xFF)))
        assertNull(ClickProtocol.heldShifts(bytes(0x23, 0x12, 0xFF, 0xFF, 0xFF, 0xFF, 0x0F)))
    }
}

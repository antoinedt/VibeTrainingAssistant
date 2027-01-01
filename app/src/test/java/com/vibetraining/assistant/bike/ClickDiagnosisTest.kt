package com.vibetraining.assistant.bike

import com.vibetraining.assistant.bike.ble.ClickDiagnosis
import com.vibetraining.assistant.bike.ble.ClickLogLine
import com.vibetraining.assistant.bike.ble.ClickProtocol
import com.vibetraining.assistant.bike.ble.ClickStats
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.ble.hex
import com.vibetraining.assistant.bike.ble.plusLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClickDiagnosisTest {
    private fun of(
        stats: ClickStats = ClickStats(),
        allowed: Boolean = true,
        bluetoothOn: Boolean = true,
        paired: Boolean = true,
        state: TrainerConnectionState = TrainerConnectionState.Connected,
        erg: Boolean = false,
    ) = ClickDiagnosis.of(allowed, bluetoothOn, paired, state, stats, erg)

    @Test
    fun namesTheFirstThingInTheWay() {
        assertEquals("Bluetooth isn't allowed", of(allowed = false, bluetoothOn = false).title)
        assertEquals("Bluetooth is off", of(bluetoothOn = false, paired = false).title)
        assertEquals("No Click paired", of(paired = false, state = TrainerConnectionState.Idle).title)
        assertEquals("The Click isn't connected", of(state = TrainerConnectionState.Connecting).title)
    }

    @Test
    fun tellsWhereAPressGetsLost() {
        val minus = ClickProtocol.POD_V2_MINUS
        assertTrue(of(ClickStats(pod = minus, received = 3, buttonMessages = 1)).title.contains("locked to Zwift"))
        assertEquals("Connected, but the Click says nothing", of().title)
        assertEquals("The Click answers, but sends no buttons yet", of(ClickStats(received = 1)).title)
        assertEquals("The Click sends buttons, but no gear change yet", of(ClickStats(received = 2, buttonMessages = 1)).title)
    }

    @Test
    fun aPressThatArrivesIsGoodNews() {
        val pressed = ClickStats(received = 2, buttonMessages = 1, shifts = 1)
        assertEquals("The Click works", of(pressed).title)
        assertTrue(of(pressed, erg = true).title.contains("ERG ignores gears"))
        assertTrue(of(pressed.copy(pod = ClickProtocol.POD_V2_MINUS)).works)
        assertFalse(of().works)
    }

    @Test
    fun theLogCountsRepeatsAndStaysShort() {
        val log = emptyList<ClickLogLine>().plusLine("1", "a").plusLine("2", "a").plusLine("3", "b")
        assertEquals(listOf("2  a  (x2)", "3  b"), log.map { it.toString() })
        assertEquals(listOf("b", "c"), log.plusLine("4", "c", max = 2).map { it.text })
        assertEquals("23 08 FF", byteArrayOf(0x23, 0x08, 0xFF.toByte()).hex())
    }
}

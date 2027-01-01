package com.vibetraining.assistant.bike.ble

import java.util.Locale

/** What the app has heard from the Click since it last connected. */
data class ClickStats(
    /** Which pod it is, see [ClickProtocol], or null when it didn't say. */
    val pod: Int? = null,
    /** Messages of any kind. */
    val received: Int = 0,
    /** Messages about buttons, including "nothing pressed". */
    val buttonMessages: Int = 0,
    /** Presses that became a gear change. */
    val shifts: Int = 0,
    val lastShift: GearShift? = null,
)

/** One line in the Click's log; [times] counts the same line arriving again in a row. */
data class ClickLogLine(val time: String, val text: String, val times: Int = 1) {
    override fun toString() = if (times > 1) "$time  $text  (x$times)" else "$time  $text"
}

/** Where a press gets lost, and what to do about it. Kept free of Android so it can be tested. */
data class ClickDiagnosis(val works: Boolean, val title: String, val advice: String) {
    companion object {
        fun of(
            allowed: Boolean,
            bluetoothOn: Boolean,
            paired: Boolean,
            state: TrainerConnectionState,
            stats: ClickStats,
            erg: Boolean,
        ): ClickDiagnosis = when {
            !allowed -> no("Bluetooth isn't allowed", "Allow nearby devices for this app, then come back here.")
            !bluetoothOn -> no("Bluetooth is off", "Switch on the phone's Bluetooth.")
            state != TrainerConnectionState.Connected && !paired ->
                no("No Click paired", "Pair it first: Indoor bike, Devices, Zwift Click.")
            state != TrainerConnectionState.Connected -> no(
                "The Click isn't connected",
                "Press a button on it to wake it. If its light blinks but it stays like this, something else may " +
                    "be holding it: close Zwift and Zwift Companion, on other devices too. Otherwise try a new battery.",
            )
            stats.shifts > 0 && erg -> ClickDiagnosis(
                true, "The Click works, but ERG ignores gears",
                "In ERG the trainer holds the watts, so shifting changes nothing. Choose Gears on the Indoor bike screen to shift.",
            )
            stats.shifts > 0 -> ClickDiagnosis(true, "The Click works", "Its presses change gear during a ride.")
            stats.pod == ClickProtocol.POD_V2_MINUS -> no(
                "This is the − side, which is locked to Zwift",
                "Pair the + side instead: Indoor bike, Devices, Zwift Click. On it, + is harder and B is easier.",
            )
            stats.received == 0 -> no(
                "Connected, but the Click says nothing",
                "Try both wake-up buttons below, pressing + after each. If it stays silent, copy the report.",
            )
            stats.buttonMessages == 0 -> no(
                "The Click answers, but sends no buttons yet",
                "Press + now. If nothing changes, try both wake-up buttons below, then copy the report.",
            )
            else -> no(
                "The Click sends buttons, but no gear change yet",
                "Press +, then − or B. If this stays, the app doesn't know that button: copy the report.",
            )
        }

        private fun no(title: String, advice: String) = ClickDiagnosis(false, title, advice)
    }
}

/** The log with [text] added, at most [max] lines; a line that repeats the last one is counted instead. */
fun List<ClickLogLine>.plusLine(time: String, text: String, max: Int = 150): List<ClickLogLine> {
    val last = lastOrNull()
    return if (last?.text == text) dropLast(1) + last.copy(time = time, times = last.times + 1)
    else (this + ClickLogLine(time, text)).takeLast(max)
}

fun ByteArray.hex(): String = joinToString(" ") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) }

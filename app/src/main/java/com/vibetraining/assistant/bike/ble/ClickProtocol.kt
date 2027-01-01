package com.vibetraining.assistant.bike.ble

/**
 * The Zwift Click's messages, kept free of Bluetooth so they can be tested. The
 * protocol is undocumented; this follows what the community worked out on real
 * hardware (ajchellew/zwiftplay, BikeControl, zwiftboard, click2keyboard).
 *
 * There are two generations. The first is one pod with + and −, and sends one
 * field per button. The second is a pair of pods and sends a bitmap of every
 * button instead. In both, 0 means pressed.
 */
object ClickProtocol {
    /** Zwift's Bluetooth company id; the first byte of its data says which pod this is. */
    const val COMPANY_ID = 0x094A
    const val POD_V1 = 0x09
    const val POD_V2_PLUS = 0x0A
    const val POD_V2_MINUS = 0x0B

    private const val BUTTONS_V1 = 0x37
    private const val BUTTONS_V2 = 0x23

    private const val V2_PLUS = 0x1000L
    private const val V2_MINUS = 0x0100L
    /** On the + pod. The − pod is locked to Zwift, so B lets the + pod shift both ways. */
    private const val V2_B = 0x0020L

    val RIDE_ON = "RideOn".toByteArray(Charsets.US_ASCII)

    /** What to write after connecting so the pod starts sending its buttons. */
    fun handshake(pod: Int?): List<ByteArray> = handshake(firstGeneration = pod == POD_V1)

    fun handshake(firstGeneration: Boolean): List<ByteArray> =
        if (firstGeneration) listOf(RIDE_ON)
        else listOf(RIDE_ON + byteArrayOf(0x02, 0x03), byteArrayOf(0x00, 0x08, 0x00), byteArrayOf(0x00, 0x08, 0x10))

    fun podName(pod: Int?): String = when (pod) {
        POD_V2_PLUS -> "Zwift Click, + side"
        POD_V2_MINUS -> "Zwift Click, − side"
        else -> "Zwift Click"
    }

    /** The shifts held down in this message, or null when it isn't about buttons. */
    fun heldShifts(message: ByteArray): Set<GearShift>? {
        if (message.isEmpty()) return null
        val fields = varintFields(message, startOffset = 1)
        return when (message[0].toInt() and 0xFF) {
            BUTTONS_V1 -> held(up = fields[1] == 0L, down = fields[2] == 0L)
            BUTTONS_V2 -> fields[1]?.let { map ->
                held(up = map and V2_PLUS == 0L, down = map and V2_MINUS == 0L || map and V2_B == 0L)
            }
            else -> null
        }
    }

    private fun held(up: Boolean, down: Boolean): Set<GearShift> = buildSet {
        if (up) add(GearShift.UP)
        if (down) add(GearShift.DOWN)
    }

    /** Minimal protobuf reader: the varint fields by number; other types are skipped. */
    private fun varintFields(data: ByteArray, startOffset: Int): Map<Int, Long> {
        val out = HashMap<Int, Long>()
        var pos = startOffset
        while (pos < data.size) {
            val (key, afterKey) = readVarint(data, pos) ?: break
            pos = afterKey
            when ((key and 0x7).toInt()) {
                0 -> {
                    val (v, next) = readVarint(data, pos) ?: break
                    out[(key ushr 3).toInt()] = v
                    pos = next
                }
                1 -> pos += 8
                2 -> {
                    val (len, next) = readVarint(data, pos) ?: break
                    if (len < 0 || len > data.size - next) break
                    pos = next + len.toInt()
                }
                5 -> pos += 4
                else -> break
            }
        }
        return out
    }

    /** Read a base-128 varint; returns (value, nextPos) or null. */
    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < data.size && shift < 64) {
            val b = data[pos].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            pos++
            if (b and 0x80 == 0) return result to pos
            shift += 7
        }
        return null
    }
}

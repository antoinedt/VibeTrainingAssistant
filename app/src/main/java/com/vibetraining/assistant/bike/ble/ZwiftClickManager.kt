package com.vibetraining.assistant.bike.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.le.ScanResult
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A shift request from a physical controller. */
enum class GearShift { UP, DOWN }

/**
 * Connects to a Zwift Click and turns its button presses into [GearShift]
 * events for the virtual gears. See [ClickProtocol] for the messages.
 */
class ZwiftClickManager(appContext: Context) :
    SimpleBleSensor(appContext, listOf(ZWIFT_SERVICE, ZWIFT_SERVICE_NEW)) {

    private val _gearEvents = MutableSharedFlow<GearShift>(extraBufferCapacity = 8)
    val gearEvents: SharedFlow<GearShift> = _gearEvents.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var keepAlive: Job? = null

    /** Which pod each scanned address is, from its advertisement. */
    private val pods = ConcurrentHashMap<String, Int>()

    /** Shifts held in the last message, so one press gives one shift. */
    private var held: Set<GearShift> = emptySet()

    // The Click sleeps and drops the link after about a minute without a press.
    override val reconnects = true

    override val subscriptions = listOf(ZWIFT_SERVICE, ZWIFT_SERVICE_NEW).flatMap {
        listOf(
            Subscription(it, ZWIFT_MEASUREMENT, indicate = false),
            Subscription(it, ZWIFT_RESPONSE, indicate = true),
        )
    }

    @SuppressLint("MissingPermission")
    override fun scanName(result: ScanResult): String? {
        val pod = result.scanRecord?.getManufacturerSpecificData(ClickProtocol.COMPANY_ID)
            ?.firstOrNull()?.toInt()?.and(0xFF)
            ?: return super.scanName(result)
        pods[result.device.address] = pod
        return when (pod) {
            ClickProtocol.POD_V1, ClickProtocol.POD_V2_PLUS, ClickProtocol.POD_V2_MINUS -> ClickProtocol.podName(pod)
            else -> super.scanName(result)
        }
    }

    override fun onConnected(gatt: BluetoothGatt) {
        held = emptySet()
        keepAlive?.cancel()
        keepAlive = scope.launch {
            ClickProtocol.handshake(pods[gatt.device.address]).forEach {
                send(it)
                delay(HANDSHAKE_GAP_MS)
            }
            while (isActive) {
                delay(KEEP_ALIVE_MS)
                send(ClickProtocol.RIDE_ON)
            }
        }
    }

    override fun onDisconnected() {
        keepAlive?.cancel()
        keepAlive = null
    }

    override fun onNotification(characteristic: UUID, value: ByteArray) {
        if (characteristic != ZWIFT_MEASUREMENT) return
        val now = ClickProtocol.heldShifts(value) ?: return
        (now - held).forEach { _gearEvents.tryEmit(it) }
        held = now
    }

    /** A Click has one of the two services; writing to the missing one does nothing. */
    private fun send(payload: ByteArray) {
        writeCharacteristic(ZWIFT_SERVICE, ZWIFT_CONTROL, payload)
        writeCharacteristic(ZWIFT_SERVICE_NEW, ZWIFT_CONTROL, payload)
    }

    companion object {
        private const val HANDSHAKE_GAP_MS = 100L
        private const val KEEP_ALIVE_MS = 3_000L

        private val ZWIFT_SERVICE: UUID = UUID.fromString("00000001-19ca-4651-86e5-fa29dcdd09d1")
        /** Some newer firmware moves the same characteristics here. */
        private val ZWIFT_SERVICE_NEW: UUID = UUID.fromString("0000fc82-0000-1000-8000-00805f9b34fb")
        private val ZWIFT_MEASUREMENT: UUID = UUID.fromString("00000002-19ca-4651-86e5-fa29dcdd09d1")
        private val ZWIFT_CONTROL: UUID = UUID.fromString("00000003-19ca-4651-86e5-fa29dcdd09d1")
        private val ZWIFT_RESPONSE: UUID = UUID.fromString("00000004-19ca-4651-86e5-fa29dcdd09d1")
        /** What a Click advertises. */
        val SERVICES = listOf(ZWIFT_SERVICE, ZWIFT_SERVICE_NEW)
    }
}

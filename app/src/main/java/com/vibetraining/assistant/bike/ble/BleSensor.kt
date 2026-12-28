package com.vibetraining.assistant.bike.ble

import android.bluetooth.le.ScanResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Common surface for a scannable / connectable BLE sensor (trainer, heart-rate
 * strap, gear controller). Lets a single scan UI drive any of them.
 */
interface BleSensor {
    val connectionState: StateFlow<TrainerConnectionState>
    val discovered: StateFlow<List<DiscoveredTrainer>>
    val connectedDeviceName: StateFlow<String?>
    /** Address of the device the link is to, or null. */
    val connectedAddress: String?
    /** False when the phone's Bluetooth is switched off or missing. */
    val bluetoothOn: Boolean

    fun startScan()
    fun stopScan()
    fun connect(address: String)
    fun disconnect()

    /** What a known device advertised, just before it is connected without the pairing screen. */
    fun seen(result: ScanResult) {}

    /** Shows [name] as being looked for; [com.vibetraining.assistant.bike.BikeDevices] connects it once it is seen. */
    fun waitFor(name: String)
    /** Ends [waitFor] when the device wasn't seen. */
    fun stopWaiting()
}

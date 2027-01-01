package com.vibetraining.assistant.bike.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.UUID

/**
 * Reusable BLE scaffolding for simple notify-based sensors (heart-rate straps,
 * gear controllers). Handles scanning by service UUID, connecting, the GATT
 * operation queue, and CCCD subscriptions. Subclasses declare which service to
 * scan for and which characteristics to subscribe to, and receive notifications.
 */
@SuppressLint("MissingPermission")
abstract class SimpleBleSensor(
    private val appContext: Context,
    private val scanServiceUuids: List<UUID>,
) : BleSensor {

    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow(TrainerConnectionState.Idle)
    override val connectionState: StateFlow<TrainerConnectionState> = _connectionState.asStateFlow()

    private val _discovered = MutableStateFlow<List<DiscoveredTrainer>>(emptyList())
    override val discovered: StateFlow<List<DiscoveredTrainer>> = _discovered.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    override val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private var gatt: BluetoothGatt? = null
    @Volatile final override var connectedAddress: String? = null
        private set
    @Volatile private var waiting = false
    override val bluetoothOn: Boolean get() = adapter?.isEnabled == true
    private val opQueue = ArrayDeque<() -> Unit>()
    private var opInFlight = false
    /** Goes up with every operation, so a late timeout can't end the next one. */
    private var opNumber = 0
    private val main = Handler(Looper.getMainLooper())
    /** The sensor finished connecting and nobody disconnected it since. */
    @Volatile private var established = false
    /** The state to go back to when a scan ends without connecting anything new. */
    private var beforeScan = TrainerConnectionState.Idle

    /** Wait for the sensor and connect again when it drops the link by itself. */
    protected open val reconnects: Boolean = false

    /** Characteristics (by service+characteristic) to subscribe to on connect. */
    protected abstract val subscriptions: List<Subscription>

    /** Called once subscriptions are set up, e.g. to send a handshake. */
    protected open fun onConnected(gatt: BluetoothGatt) {}

    /** Told each step of the connection, for a log. */
    protected open fun trace(text: String) {}

    /** Called when the link ends, whoever ended it. */
    protected open fun onDisconnected() {}

    /** The name to list a scanned device under, or null to leave it out. */
    protected open fun scanName(result: ScanResult): String? =
        result.device.name ?: result.scanRecord?.deviceName

    /** Delivered for every notification on a subscribed characteristic. */
    protected abstract fun onNotification(characteristic: UUID, value: ByteArray)

    data class Subscription(val service: UUID, val characteristic: UUID, val indicate: Boolean = false)

    // --------------------------------------------------------------- scanning

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = scanName(result) ?: return
            val entry = DiscoveredTrainer(device.address, name, result.rssi)
            if (_discovered.value.none { it.address == entry.address }) {
                _discovered.value = _discovered.value + entry
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _connectionState.value = TrainerConnectionState.Failed
        }
    }

    override fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: run {
            _connectionState.value = TrainerConnectionState.Failed
            return
        }
        // Android refuses to start a scan that is already running.
        stopScan()
        _discovered.value = emptyList()
        beforeScan = _connectionState.value
        _connectionState.value = TrainerConnectionState.Scanning
        val filters = scanServiceUuids.map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it)).build() }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(filters, settings, scanCallback)
    }

    override fun stopScan() {
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        if (_connectionState.value == TrainerConnectionState.Scanning) {
            _connectionState.value = if (established) beforeScan else TrainerConnectionState.Idle
        }
    }

    // --------------------------------------------------------------- connection

    override fun connect(address: String) {
        stopScan()
        val device = adapter?.getRemoteDevice(address) ?: return
        // A remembered device keeps the name it was paired under.
        val known = _connectedDeviceName.value.takeIf { waiting }
        endLink()
        waiting = false
        connectedAddress = address
        _connectionState.value = TrainerConnectionState.Connecting
        _connectedDeviceName.value = known
            ?: _discovered.value.firstOrNull { it.address == address }?.name ?: device.name
        gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    override fun disconnect() {
        endLink()
        waiting = false
        connectedAddress = null
        _connectionState.value = TrainerConnectionState.Disconnected
        _connectedDeviceName.value = null
    }

    override fun seen(result: ScanResult) { scanName(result) }

    override fun waitFor(name: String) {
        if (established) return
        waiting = true
        _connectedDeviceName.value = name
        _connectionState.value = TrainerConnectionState.Connecting
    }

    override fun stopWaiting() {
        if (!waiting) return
        waiting = false
        if (_connectionState.value == TrainerConnectionState.Connecting) _connectionState.value = TrainerConnectionState.Idle
    }

    private fun endLink() {
        established = false
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        resetState()
        onDisconnected()
    }

    @Synchronized
    private fun resetState() {
        opQueue.clear()
        opInFlight = false
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (gatt != null && gatt !== g) return // a link that was replaced since
            trace("${if (newState == BluetoothProfile.STATE_CONNECTED) "Connected" else "Disconnected"} (status $status)")
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> g.discoverServices()
                BluetoothProfile.STATE_DISCONNECTED -> {
                    resetState()
                    onDisconnected()
                    if (reconnects && established) {
                        // Connects again as soon as the sensor wakes up and advertises.
                        _connectionState.value = TrainerConnectionState.Connecting
                        g.connect()
                    } else {
                        established = false
                        g.close()
                        if (gatt === g) gatt = null
                        _connectionState.value = TrainerConnectionState.Disconnected
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                trace("Reading its services failed (status $status)")
                _connectionState.value = TrainerConnectionState.Failed
                return
            }
            val found = subscriptions.mapNotNull { sub ->
                g.getService(sub.service)?.getCharacteristic(sub.characteristic)?.let { it to sub.indicate }
            }
            trace("Channels to listen to: " + found.joinToString { (ch, _) -> ch.uuid.toString().take(8) }.ifEmpty { "none" })
            if (found.isEmpty()) {
                // Nothing here to listen to, so don't claim to be connected.
                endLink()
                _connectionState.value = TrainerConnectionState.Failed
                return
            }
            found.forEach { (ch, indicate) -> enqueue { subscribe(g, ch, indicate) } }
            runQueue()
            established = true
            _connectionState.value = TrainerConnectionState.Connected
            onConnected(g)
        }

        @Deprecated("Compatible callback for API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            onNotification(ch.uuid, ch.value ?: return)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            ch: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            onNotification(ch.uuid, value)
        }

        @Suppress("DEPRECATION")
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            trace("Listening to ${d.characteristic.uuid.toString().take(8)}: ${if (status == BluetoothGatt.GATT_SUCCESS) "yes" else "refused (status $status)"}")
            operationCompleted()
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) trace("Sending failed (status $status)")
            operationCompleted()
        }
    }

    /** Queue a write to a characteristic (e.g. a handshake). */
    protected fun writeCharacteristic(service: UUID, characteristic: UUID, payload: ByteArray) {
        val g = gatt ?: return
        val ch = g.getService(service)?.getCharacteristic(characteristic) ?: return
        enqueue { performWrite(g, ch, payload) }
        runQueue()
    }

    // --------------------------------------------------------------- GATT queue

    @Synchronized
    private fun enqueue(op: () -> Unit) { opQueue.add(op) }

    @Synchronized
    private fun runQueue() {
        if (opInFlight) return
        val next = opQueue.poll() ?: return
        opInFlight = true
        val number = ++opNumber
        // Android sometimes never answers; without this, nothing would be sent or heard again.
        main.postDelayed({ timedOut(number) }, OP_TIMEOUT_MS)
        next()
    }

    @Synchronized
    private fun timedOut(number: Int) {
        if (!opInFlight || number != opNumber) return
        trace("No answer from Bluetooth, going on")
        operationCompleted()
    }

    @Synchronized
    private fun operationCompleted() {
        opInFlight = false
        runQueue()
    }

    @Suppress("DEPRECATION")
    private fun subscribe(g: BluetoothGatt, ch: BluetoothGattCharacteristic, indicate: Boolean) {
        g.setCharacteristicNotification(ch, true)
        val cccd = ch.getDescriptor(TrainerProfiles.CLIENT_CHARACTERISTIC_CONFIG)
        if (cccd == null) {
            trace("Can't listen to ${ch.uuid.toString().take(8)}")
            operationCompleted()
            return
        }
        cccd.value = if (indicate) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        if (!g.writeDescriptor(cccd)) {
            trace("Android refused to listen to ${ch.uuid.toString().take(8)}")
            operationCompleted()
        }
    }

    @Suppress("DEPRECATION")
    private fun performWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, payload: ByteArray) {
        ch.writeType = if (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        ch.value = payload
        if (!g.writeCharacteristic(ch)) {
            trace("Android refused to send")
            operationCompleted()
        }
    }

    private companion object {
        const val OP_TIMEOUT_MS = 5_000L
    }
}

package com.vibetraining.assistant.bike.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import java.util.UUID

/**
 * Listens for devices that were paired before and says when one is in range. One scan serves
 * them all, because Android stops answering an app that starts scans too often. It compares
 * addresses itself: a scan filter on an address misses devices that use a random one, which
 * most sensors do. Everything runs on the main thread.
 */
@SuppressLint("MissingPermission")
class KnownDeviceWatcher(context: Context, services: List<UUID>) {
    private val manager = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
    private val filters = services.map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it)).build() }
    private val main = Handler(Looper.getMainLooper())
    private val wanted = HashMap<String, (ScanResult) -> Unit>()
    private var scanning = false

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val found = wanted.remove(result.device.address) ?: return
            if (wanted.isEmpty()) stop()
            found(result)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w("KnownDeviceWatcher", "scan failed: $errorCode")
            scanning = false
        }
    }

    private val keepGoing = object : Runnable {
        override fun run() {
            if (wanted.isEmpty()) return
            start()
            main.postDelayed(this, RETRY_MS)
        }
    }

    /** Calls [onSeen] once, when [address] is in range. */
    fun want(address: String, onSeen: (ScanResult) -> Unit) {
        wanted[address] = onSeen
        main.removeCallbacks(keepGoing)
        keepGoing.run()
    }

    fun drop(address: String) {
        if (wanted.remove(address) != null && wanted.isEmpty()) stop()
    }

    /** Starts the scan unless it runs already. Tried again later when Bluetooth is off. */
    private fun start() {
        val adapter = manager?.adapter
        if (adapter?.isEnabled != true) { scanning = false; return }
        if (scanning) return
        val scanner = adapter.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanning = runCatching { scanner.startScan(filters, settings, callback) }.isSuccess
    }

    private fun stop() {
        main.removeCallbacks(keepGoing)
        if (!scanning) return
        scanning = false
        runCatching { manager?.adapter?.bluetoothLeScanner?.stopScan(callback) }
    }

    private companion object {
        /** Also Android's window for counting scan starts, so a retry never adds to a refusal. */
        const val RETRY_MS = 10_000L
    }
}

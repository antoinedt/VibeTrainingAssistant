package com.vibetraining.assistant.bike

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vibetraining.assistant.bike.ble.BleSensor
import com.vibetraining.assistant.bike.ble.HeartRateManager
import com.vibetraining.assistant.bike.ble.KnownDeviceWatcher
import com.vibetraining.assistant.bike.ble.TrainerConnectionManager
import com.vibetraining.assistant.bike.ble.TrainerConnectionState
import com.vibetraining.assistant.bike.ble.TrainerProfiles
import com.vibetraining.assistant.bike.ble.ZwiftClickManager
import com.vibetraining.assistant.data.AppJson
import com.vibetraining.assistant.data.dataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The three things the bike section pairs with. */
enum class BikeRole(val key: String) { TRAINER("trainer"), HEART_RATE("heart_rate"), CLICK("click") }

/** A device paired before: its address and the name to show. */
@Serializable
data class SavedDevice(val address: String, val name: String)

/**
 * App-wide Bluetooth connections for the indoor bike section, so the trainer,
 * heart-rate strap and Zwift Click stay connected while moving between screens.
 *
 * The last device connected in each role is remembered. While the bike section or a ride is
 * open ([open]), a remembered device that isn't connected is looked for and connected when it
 * is in range, which also brings the trainer back after a drop. Pairing another one replaces
 * it; [forget] removes it. All of this runs on the main thread.
 */
object BikeDevices {
    @Volatile private var ready = false
    lateinit var trainer: TrainerConnectionManager; private set
    lateinit var heartRate: HeartRateManager; private set
    lateinit var click: ZwiftClickManager; private set

    private lateinit var app: Context
    private lateinit var watcher: KnownDeviceWatcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val loaded = CompletableDeferred<Unit>()

    private val _saved = MutableStateFlow<Map<BikeRole, SavedDevice>>(emptyMap())
    /** What is remembered for each role. */
    val saved: StateFlow<Map<BikeRole, SavedDevice>> = _saved.asStateFlow()

    /** The bike section is on screen or a ride is going. */
    private var active = false
    /** Disconnected by hand: left alone until the bike section is opened again. */
    private val leftAlone = mutableSetOf<BikeRole>()
    /** The pairing screen is open for this role, so nothing connects behind its back. */
    private var pairing: BikeRole? = null

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            app = context.applicationContext
            trainer = TrainerConnectionManager(app)
            heartRate = HeartRateManager(app)
            click = ZwiftClickManager(app)
            watcher = KnownDeviceWatcher(
                app,
                listOf(TrainerProfiles.FTMS_SERVICE, TrainerProfiles.CYCLING_POWER_SERVICE) +
                    HeartRateManager.SERVICES + ZwiftClickManager.SERVICES,
            )
            scope.launch {
                runCatching {
                    app.dataStore.edit {
                        // Rides now go to Garmin through Garmin's own Import page, so drop any
                        // token left by the old direct-upload login.
                        it.remove(stringPreferencesKey("garmin_oauth_token"))
                        it.remove(stringPreferencesKey("garmin_oauth_secret"))
                    }
                }
                val prefs = runCatching { app.dataStore.data.first() }.getOrNull()
                _saved.value = BikeRole.entries.mapNotNull { role ->
                    val text = prefs?.get(key(role)) ?: return@mapNotNull null
                    runCatching { role to AppJson.compact.decodeFromString(SavedDevice.serializer(), text) }.getOrNull()
                }.toMap()
                loaded.complete(Unit)
                BikeRole.entries.forEach { role -> launch { supervise(role) } }
            }
            ready = true
        }
    }

    fun sensor(role: BikeRole): BleSensor = when (role) {
        BikeRole.TRAINER -> trainer
        BikeRole.HEART_RATE -> heartRate
        BikeRole.CLICK -> click
    }

    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun allowed(context: Context): Boolean =
        permissions().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** The bike section opened: start looking for the remembered devices. */
    fun open() {
        active = true
        leftAlone.clear()
        scope.launch {
            loaded.await()
            BikeRole.entries.forEach(::lookFor)
        }
    }

    /** The bike section closed with no ride going: stop looking. Connected devices stay connected. */
    fun close() {
        active = false
        BikeRole.entries.forEach(::stopLooking)
    }

    fun beginPairing(role: BikeRole) {
        pairing = role
        stopLooking(role)
    }

    fun endPairing(role: BikeRole) {
        if (pairing == role) pairing = null
        lookFor(role)
    }

    /** Ends the link but keeps the device for next time. */
    fun disconnect(role: BikeRole) {
        leftAlone += role
        stopLooking(role)
        sensor(role).disconnect()
    }

    /** Ends the link and removes the device, so it no longer connects by itself. */
    fun forget(role: BikeRole) {
        disconnect(role)
        _saved.value = _saved.value - role
        scope.launch { runCatching { app.dataStore.edit { it.remove(key(role)) } } }
    }

    private suspend fun supervise(role: BikeRole) {
        val sensor = sensor(role)
        sensor.connectionState.collect { st ->
            when (st) {
                TrainerConnectionState.Connected -> remember(role, sensor)
                TrainerConnectionState.Disconnected, TrainerConnectionState.Failed, TrainerConnectionState.Idle -> {
                    delay(1_000)
                    lookFor(role)
                }
                TrainerConnectionState.Scanning, TrainerConnectionState.Connecting -> Unit
            }
        }
    }

    private suspend fun remember(role: BikeRole, sensor: BleSensor) {
        val address = sensor.connectedAddress ?: return
        leftAlone -= role
        val name = sensor.connectedDeviceName.value ?: _saved.value[role]?.takeIf { it.address == address }?.name ?: "Device"
        val device = SavedDevice(address, name)
        if (_saved.value[role] == device) return
        _saved.value.get(role)?.let { watcher.drop(it.address) }
        _saved.value = _saved.value + (role to device)
        runCatching { app.dataStore.edit { it[key(role)] = AppJson.compact.encodeToString(SavedDevice.serializer(), device) } }
    }

    private fun lookFor(role: BikeRole) {
        val device = _saved.value[role] ?: return
        if (!active || role in leftAlone || pairing == role || !allowed(app)) return
        val sensor = sensor(role)
        when (sensor.connectionState.value) {
            TrainerConnectionState.Connected, TrainerConnectionState.Connecting, TrainerConnectionState.Scanning -> return
            else -> Unit
        }
        sensor.waitFor(device.name)
        watcher.want(device.address) { result ->
            sensor.seen(result)
            sensor.connect(device.address)
        }
    }

    private fun stopLooking(role: BikeRole) {
        _saved.value[role]?.let { watcher.drop(it.address) }
        sensor(role).stopWaiting()
    }

    private fun key(role: BikeRole) = stringPreferencesKey("bike_device_${role.key}")
}

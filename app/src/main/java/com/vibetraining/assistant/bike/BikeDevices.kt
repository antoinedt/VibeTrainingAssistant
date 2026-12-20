package com.vibetraining.assistant.bike

import android.content.Context
import com.vibetraining.assistant.bike.ble.HeartRateManager
import com.vibetraining.assistant.bike.ble.TrainerConnectionManager
import com.vibetraining.assistant.bike.ble.ZwiftClickManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vibetraining.assistant.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * App-wide Bluetooth connections for the indoor bike section, so the trainer,
 * heart-rate strap and Zwift Click stay connected while moving between screens.
 */
object BikeDevices {
    @Volatile private var ready = false
    lateinit var trainer: TrainerConnectionManager; private set
    lateinit var heartRate: HeartRateManager; private set
    lateinit var click: ZwiftClickManager; private set

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val app = context.applicationContext
            trainer = TrainerConnectionManager(app)
            heartRate = HeartRateManager(app)
            click = ZwiftClickManager(app)
            // Rides now go to Garmin through Garmin's own Import page, so drop any
            // token left by the old direct-upload login.
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    app.dataStore.edit {
                        it.remove(stringPreferencesKey("garmin_oauth_token"))
                        it.remove(stringPreferencesKey("garmin_oauth_secret"))
                    }
                }
            }
            ready = true
        }
    }
}

package com.vibetraining.assistant.bike

import android.content.Context
import com.vibetraining.assistant.bike.ble.HeartRateManager
import com.vibetraining.assistant.bike.ble.TrainerConnectionManager
import com.vibetraining.assistant.bike.ble.ZwiftClickManager
import com.vibetraining.assistant.bike.garmin.GarminRepository
import com.vibetraining.assistant.data.dataStore

/**
 * App-wide Bluetooth connections for the indoor bike section, so the trainer,
 * heart-rate strap and Zwift Click stay connected while moving between screens.
 */
object BikeDevices {
    @Volatile private var ready = false
    lateinit var trainer: TrainerConnectionManager; private set
    lateinit var heartRate: HeartRateManager; private set
    lateinit var click: ZwiftClickManager; private set
    lateinit var garmin: GarminRepository; private set

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val app = context.applicationContext
            trainer = TrainerConnectionManager(app)
            heartRate = HeartRateManager(app)
            click = ZwiftClickManager(app)
            garmin = GarminRepository(app.dataStore)
            ready = true
        }
    }
}

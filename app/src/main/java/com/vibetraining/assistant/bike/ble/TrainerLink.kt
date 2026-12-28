package com.vibetraining.assistant.bike.ble

import kotlinx.coroutines.flow.StateFlow

/** What a ride needs from the trainer, so the ride engine can run without Bluetooth in tests. */
interface TrainerLink {
    val connectionState: StateFlow<TrainerConnectionState>
    val trainerData: StateFlow<TrainerData>
    fun setSimulationGrade(gradePercent: Double)
    fun setTargetPower(watts: Int)
}

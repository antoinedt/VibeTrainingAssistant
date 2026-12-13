package com.vibetraining.assistant.bike.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.data.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The one rider profile plus the indoor bike section's own choices. */
data class BikeSettings(
    val weightKg: Float = 75f,
    val ftp: Int = 200,
    val mode: ResistanceMode = ResistanceMode.GEARS,
    /** Game look: "chicago", "storm" or "neon". */
    val theme: String = "chicago",
    /** Which of the riders you ride as, see [BikeRiders]. */
    val rider: String = BikeRiders.DEFAULT,
    /** True once Strava was authorized with upload rights from this section. */
    val stravaCanWrite: Boolean = false,
)

object BikeThemes {
    val all = listOf(
        "chicago" to "Chicago coach chase",
        "storm" to "Storm Valley",
        "neon" to "Neon city",
        "nyc" to "New York",
        "montreal" to "Montréal",
        "london" to "London",
        "paris" to "Paris",
        "berlin" to "Berlin",
        "tokyo" to "Tokyo",
        "boston" to "Boston",
    )
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: all.first().second
}

/** The riders the game can draw; the keys match RIDERS in assets/game/game2.js. */
object BikeRiders {
    val all = listOf(
        "redteam" to "Red team",
        "beard" to "Bearded rouleur",
        "champ" to "National champ",
        "sprinter" to "Sprinter",
        "goldbot" to "Gold bot",
    )
    const val DEFAULT = "redteam"
    /** A saved key from an older build may name a rider that is gone: fall back to the first one. */
    fun valid(key: String?) = if (all.any { it.first == key }) key!! else DEFAULT
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: all.first().second
}

class BikeSettingsStore(private val context: Context) {
    private object K {
        val WEIGHT = floatPreferencesKey("bike_weight_kg")
        val FTP = intPreferencesKey("bike_ftp")
        val MODE = stringPreferencesKey("bike_mode")
        val THEME = stringPreferencesKey("bike_theme")
        val RIDER = stringPreferencesKey("bike_rider")
        val STRAVA_WRITE = booleanPreferencesKey("strava_can_write")
    }

    val settings: Flow<BikeSettings> = context.dataStore.data.map { p ->
        BikeSettings(
            weightKg = p[K.WEIGHT] ?: 75f,
            ftp = p[K.FTP] ?: 200,
            mode = runCatching { ResistanceMode.valueOf(p[K.MODE] ?: "GEARS") }.getOrDefault(ResistanceMode.GEARS),
            theme = p[K.THEME] ?: "chicago",
            rider = BikeRiders.valid(p[K.RIDER]),
            stravaCanWrite = p[K.STRAVA_WRITE] ?: false,
        )
    }

    suspend fun saveProfile(weightKg: Float, ftp: Int) = context.dataStore.edit {
        it[K.WEIGHT] = weightKg.coerceIn(30f, 200f)
        it[K.FTP] = ftp.coerceIn(50, 600)
    }
    suspend fun saveMode(mode: ResistanceMode) = context.dataStore.edit { it[K.MODE] = mode.name }
    suspend fun saveTheme(theme: String) = context.dataStore.edit { it[K.THEME] = theme }
    suspend fun saveRider(rider: String) = context.dataStore.edit { it[K.RIDER] = rider }
    suspend fun saveStravaCanWrite(v: Boolean) = context.dataStore.edit { it[K.STRAVA_WRITE] = v }
}

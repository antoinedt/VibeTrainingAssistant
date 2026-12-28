package com.vibetraining.assistant.bike.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vibetraining.assistant.bike.session.ResistanceMode
import com.vibetraining.assistant.data.WeightStore
import com.vibetraining.assistant.data.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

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
    /** Chosen chaser, or "auto" for the look's own; see [BikeChasers]. Only earned ones are offered. */
    val chaser: String = BikeChasers.AUTO,
    /** Coach in the coach-chase looks: "sarge" or an earned one. */
    val coach: String = "sarge",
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
        // Earned on the Road to Chicago; offered only once unlocked.
        "lakefront" to "Lakefront kit",
        "climber" to "Polka dot climber",
        "bleu" to "Montréal bleu",
        "champion" to "Chicago gold",
    )
    const val DEFAULT = "redteam"
    /** A saved key from an older build may name a rider that is gone: fall back to the first one. */
    fun valid(key: String?) = if (all.any { it.first == key }) key!! else DEFAULT
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: all.first().second
}

/** Chasers the game can draw (keys match CHASERS in game2.js). Offered only once earned. */
object BikeChasers {
    const val AUTO = "auto"
    val all = listOf(
        "neko_calico" to "Calico lucky cat",
        "neko_lantern" to "Lantern cat",
        "neko_chrome" to "Chrome cat bot",
        "neko_neon" to "Neon sign cat",
        "cruiser" to "Hover cruiser",
        "spider" to "Spider mech",
        "neko" to "Lucky cat mech",
        "oni" to "Oni rider",
        "dragon" to "Neon dragon",
    )
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: "Look's own chaser"
}

class BikeSettingsStore(private val context: Context) {
    private object K {
        val WEIGHT = floatPreferencesKey("bike_weight_kg")
        val FTP = intPreferencesKey("bike_ftp")
        val MODE = stringPreferencesKey("bike_mode")
        val THEME = stringPreferencesKey("bike_theme")
        val RIDER = stringPreferencesKey("bike_rider")
        val STRAVA_WRITE = booleanPreferencesKey("strava_can_write")
        val CHASER = stringPreferencesKey("bike_chaser")
        val COACH = stringPreferencesKey("bike_coach")
    }

    init { WeightStore.init(context) }

    /** The weight is the newest one in the Calendar. The one typed here before the two were joined only stands in until there is one. */
    val settings: Flow<BikeSettings> = context.dataStore.data.combine(WeightStore.weights) { p, weights ->
        BikeSettings(
            weightKg = WeightStore.latest(weights)?.toFloat()?.coerceIn(30f, 200f) ?: p[K.WEIGHT] ?: 75f,
            ftp = p[K.FTP] ?: 200,
            mode = runCatching { ResistanceMode.valueOf(p[K.MODE] ?: "GEARS") }.getOrDefault(ResistanceMode.GEARS),
            theme = p[K.THEME] ?: "chicago",
            rider = BikeRiders.valid(p[K.RIDER]),
            stravaCanWrite = p[K.STRAVA_WRITE] ?: false,
            chaser = p[K.CHASER] ?: BikeChasers.AUTO,
            coach = p[K.COACH] ?: "sarge",
        )
    }

    suspend fun saveFtp(ftp: Int) = context.dataStore.edit { it[K.FTP] = ftp.coerceIn(50, 600) }
    suspend fun saveMode(mode: ResistanceMode) = context.dataStore.edit { it[K.MODE] = mode.name }
    suspend fun saveTheme(theme: String) = context.dataStore.edit { it[K.THEME] = theme }
    suspend fun saveRider(rider: String) = context.dataStore.edit { it[K.RIDER] = rider }
    suspend fun saveChaser(key: String) = context.dataStore.edit { it[K.CHASER] = key }
    suspend fun saveCoach(key: String) = context.dataStore.edit { it[K.COACH] = key }
    suspend fun saveStravaCanWrite(v: Boolean) = context.dataStore.edit { it[K.STRAVA_WRITE] = v }
}

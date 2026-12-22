package com.vibetraining.assistant.gym.data

import androidx.annotation.DrawableRes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

enum class MuscleGroup(val displayName: String) {
    CHEST("Chest"),
    BACK("Back"),
    LEGS("Legs"),
    SHOULDERS("Shoulders"),
    ARMS("Arms"),
    CORE("Core"),
    FULL_BODY("Full Body")
}

@Serializable
enum class Equipment(val displayName: String, val description: String) {
    BODYWEIGHT("Bodyweight / Floor Mat", "No gear needed — mat or flat floor"),
    DUMBBELLS("Dumbbells", "Fixed or adjustable dumbbells"),
    BARBELL("Barbell & Plates", "Olympic or standard barbell"),
    SQUAT_RACK("Squat Rack / Power Cage", "Rack for squats and overhead lifts"),
    FLAT_BENCH("Flat Weight Bench", "Standard horizontal bench for presses & split squats"),
    ADJUSTABLE_BENCH("Adjustable Weight Bench", "Incline/decline bench for angled presses"),
    CABLE_MACHINE("Cable Machine", "Pulley tower / lat pulldown station"),
    PULL_UP_BAR("Pull-Up Bar", "Overhead bar or doorway bar"),
    KETTLEBELL("Kettlebell", "Single or pair of kettlebells"),
    RESISTANCE_BANDS("Resistance Bands", "Mini-loop or long elastic bands"),
    PLYO_BOX("Plyo Box / Step", "Sturdy box, stair, or raised step");

    /** A short name for pills and tight rows: "Squat Rack", "Barbell", "Bodyweight". */
    val shortName: String get() = displayName.substringBefore(" / ").substringBefore(" & ").removeSuffix(" Weight Bench").let {
        if (it == "Flat" || it == "Adjustable") "$it bench" else it
    }
}

@Serializable
enum class SessionCategory(val displayName: String, val focusDescription: String) {
    RUNNERS("Runners", "Stride power, hip stability & running resilience"),
    UPPER_BODY("Upper Body", "Chest, back, shoulders & arms"),
    LOWER_BODY("Lower Body", "Quads, hamstrings, glutes & calves"),
    FULL_BODY("Full Body", "Balanced total-body strength routines"),
    CORE("Core & Abs", "Trunk stability, obliques & anti-rotation"),
    CONDITIONING("Conditioning & HIIT", "High-energy circuits & metabolic power"),
    MOBILITY("Recovery & Prehab", "Low-impact activation & joint health"),
    CUSTOM("Custom", "Your own personalized training plans")
}

@Serializable
enum class WeightUnit(val label: String, val step: Double) {
    KG("kg", 2.5),
    LB("lb", 5.0)
}

@Serializable
data class AppSettings(
    val accessibleEquipment: Set<Equipment> = Equipment.entries.toSet(),
    val onlyShowMyEquipment: Boolean = false,
    val defaultWeightUnit: WeightUnit = WeightUnit.KG
)

data class Exercise(
    val id: String,
    val name: String,
    val muscleGroup: MuscleGroup,
    val secondaryMuscles: List<String>,
    val equipment: String,
    val requiredEquipment: Set<Equipment> = setOf(Equipment.BODYWEIGHT),
    val runnerFriendly: Boolean = false,
    val usesWeight: Boolean,
    val isTimedByDefault: Boolean = false,
    val defaultSets: Int = 3,
    val defaultReps: Int = 10,
    val defaultDurationSeconds: Int = 45,
    val defaultWeightKg: Double? = null,
    @DrawableRes val imageRes: Int,
    val summary: String,
    val instructions: List<String>,
    val tips: List<String>
) {
    fun isAccessibleWith(owned: Set<Equipment>): Boolean {
        val nonBodyweight = requiredEquipment.filter { it != Equipment.BODYWEIGHT }
        if (nonBodyweight.isEmpty()) {
            return Equipment.BODYWEIGHT in owned || owned.isEmpty()
        }
        return requiredEquipment.all { it in owned }
    }

    fun missingEquipment(owned: Set<Equipment>): List<Equipment> =
        requiredEquipment.filter { it !in owned }
}

@Serializable
data class SessionExerciseConfig(
    val id: String = UUID.randomUUID().toString(),
    val exerciseId: String,
    val sets: Int = 3,
    val isTimed: Boolean = false,
    val reps: Int = 10,
    val durationSeconds: Int = 45,
    val targetWeight: Double? = null,
    val restBetweenSetsSeconds: Int = 60,
    val pauseAfterExerciseSeconds: Int = 90
)

@Serializable
data class SessionTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val category: SessionCategory = SessionCategory.FULL_BODY,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val exercises: List<SessionExerciseConfig> = emptyList(),
    val updatedAtIso: String = ""
) {
    fun estimatedDurationSeconds(): Int {
        if (exercises.isEmpty()) return 0
        var total = 0
        exercises.forEachIndexed { index, cfg ->
            val workPerSet = if (cfg.isTimed) cfg.durationSeconds else (cfg.reps * 4).coerceAtLeast(25)
            total += cfg.sets * workPerSet
            if (cfg.sets > 1) {
                total += (cfg.sets - 1) * cfg.restBetweenSetsSeconds
            }
            if (index < exercises.lastIndex) {
                total += cfg.pauseAfterExerciseSeconds
            }
        }
        return total
    }

    fun missingEquipment(owned: Set<Equipment>): List<Equipment> {
        val missing = linkedSetOf<Equipment>()
        for (cfg in exercises) {
            val ex = ExerciseCatalog.findById(cfg.exerciseId) ?: continue
            missing.addAll(ex.missingEquipment(owned))
        }
        return missing.toList()
    }
}

@Serializable
data class CompletedSetLog(
    val setNumber: Int,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val weight: Double? = null,
    val weightUnit: String? = null,
    val completed: Boolean = true
)

@Serializable
data class CompletedExerciseLog(
    val exerciseId: String,
    val exerciseName: String,
    val muscleGroup: String,
    val usesWeight: Boolean,
    val pauseAfterSeconds: Int = 0,
    val sets: List<CompletedSetLog> = emptyList()
)

@Serializable
data class CompletedSession(
    val schemaVersion: Int = 1,
    val id: String = UUID.randomUUID().toString(),
    val sessionTemplateId: String? = null,
    val sessionName: String,
    val date: String, // YYYY-MM-DD
    val startedAt: String, // ISO-8601 local date-time
    val completedAt: String, // ISO-8601 local date-time
    val durationSeconds: Int,
    val weightUnit: String = WeightUnit.KG.label,
    val notes: String = "",
    val totalVolume: Double = 0.0,
    val savedFileName: String? = null,
    val exercises: List<CompletedExerciseLog> = emptyList()
)

object GymJson {
    val pretty: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSession(session: CompletedSession): String =
        pretty.encodeToString(CompletedSession.serializer(), session)

    fun decodeSession(raw: String): CompletedSession =
        pretty.decodeFromString(CompletedSession.serializer(), raw)

    fun encodeTemplates(templates: List<SessionTemplate>): String =
        pretty.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(SessionTemplate.serializer()),
            templates
        )

    fun decodeTemplates(raw: String): List<SessionTemplate> =
        pretty.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(SessionTemplate.serializer()),
            raw
        )

    fun encodeSettings(settings: AppSettings): String =
        pretty.encodeToString(AppSettings.serializer(), settings)

    fun decodeSettings(raw: String): AppSettings =
        pretty.decodeFromString(AppSettings.serializer(), raw)
}

object GymFormatters {
    fun formatDuration(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationShort(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val minutes = clamped / 60
        val seconds = clamped % 60
        return when {
            minutes == 0 -> "${seconds}s"
            seconds == 0 -> "${minutes}m"
            else -> "${minutes}m ${seconds}s"
        }
    }

    fun formatWeight(weight: Double): String {
        return if (weight % 1.0 == 0.0) {
            weight.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", weight)
        }
    }

    fun calculateTotalVolume(exercises: List<CompletedExerciseLog>): Double {
        var total = 0.0
        for (ex in exercises) {
            if (!ex.usesWeight) continue
            for (set in ex.sets) {
                if (!set.completed) continue
                val w = set.weight ?: continue
                val multiplier = set.reps ?: 1
                total += w * multiplier
            }
        }
        return kotlin.math.round(total * 10.0) / 10.0
    }

    fun suggestedJsonFileName(session: CompletedSession): String {
        val slug = session.sessionName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "workout" }
            .take(32)
        val timePart = session.completedAt
            .substringAfter("T", "000000")
            .replace(":", "")
            .take(6)
            .padEnd(6, '0')
        return "${session.date}_${slug}_${timePart}.json"
    }
}

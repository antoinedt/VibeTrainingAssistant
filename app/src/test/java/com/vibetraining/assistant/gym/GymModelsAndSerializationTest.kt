package com.vibetraining.assistant.gym

import com.vibetraining.assistant.gym.data.AppSettings
import com.vibetraining.assistant.gym.data.CompletedExerciseLog
import com.vibetraining.assistant.gym.data.CompletedSession
import com.vibetraining.assistant.gym.data.CompletedSetLog
import com.vibetraining.assistant.gym.data.Equipment
import com.vibetraining.assistant.gym.data.ExerciseCatalog
import com.vibetraining.assistant.gym.data.GymFormatters
import com.vibetraining.assistant.gym.data.GymJson
import com.vibetraining.assistant.gym.data.SessionCategory
import com.vibetraining.assistant.gym.data.SessionExerciseConfig
import com.vibetraining.assistant.gym.data.SessionTemplate
import com.vibetraining.assistant.gym.data.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GymModelsAndSerializationTest {

    @Test
    fun catalogHas34IllustratedExercisesIncludingRunnerSet() {
        assertEquals(34, ExerciseCatalog.all.size)
        assertTrue(ExerciseCatalog.all.any { it.usesWeight })
        assertTrue(ExerciseCatalog.all.any { !it.usesWeight })
        assertTrue(ExerciseCatalog.all.any { it.isTimedByDefault })
        assertTrue(ExerciseCatalog.all.count { it.runnerFriendly } >= 14)
        assertNotNull(ExerciseCatalog.findById("dumbbell_chest_fly"))
        assertNotNull(ExerciseCatalog.findById("incline_dumbbell_row"))
        assertNotNull(ExerciseCatalog.findById("barbell_hip_thrust"))
        assertNotNull(ExerciseCatalog.findById("banded_monster_walks"))
        assertNotNull(ExerciseCatalog.findById("russian_twists"))
        ExerciseCatalog.all.forEach { ex ->
            assertTrue("Missing instructions for ${ex.id}", ex.instructions.isNotEmpty())
            assertTrue("Missing tips for ${ex.id}", ex.tips.isNotEmpty())
            assertTrue("Missing equipment tags for ${ex.id}", ex.requiredEquipment.isNotEmpty())
            assertTrue("Invalid drawable res for ${ex.id}", ex.imageRes != 0)
        }
    }

    @Test
    fun flatAndAdjustableBenchAreSeparateEquipmentOptions() {
        assertTrue(Equipment.FLAT_BENCH in Equipment.entries)
        assertTrue(Equipment.ADJUSTABLE_BENCH in Equipment.entries)

        val flatBenchPress = ExerciseCatalog.findById("barbell_bench_press")!!
        val inclineDbPress = ExerciseCatalog.findById("incline_dumbbell_press")!!

        val onlyFlatBenchGear = setOf(Equipment.BARBELL, Equipment.DUMBBELLS, Equipment.FLAT_BENCH)
        assertTrue(flatBenchPress.isAccessibleWith(onlyFlatBenchGear))
        assertFalse(inclineDbPress.isAccessibleWith(onlyFlatBenchGear))

        val onlyAdjustableBenchGear = setOf(Equipment.BARBELL, Equipment.DUMBBELLS, Equipment.ADJUSTABLE_BENCH)
        assertFalse(flatBenchPress.isAccessibleWith(onlyAdjustableBenchGear))
        assertTrue(inclineDbPress.isAccessibleWith(onlyAdjustableBenchGear))
    }

    @Test
    fun equipmentFilteringAndExerciseProposalsRespectOwnedEquipment() {
        val bodyweightOnly = setOf(Equipment.BODYWEIGHT)
        val benchPress = ExerciseCatalog.findById("barbell_bench_press")!!
        val gluteBridge = ExerciseCatalog.findById("glute_bridge")!!
        val clamshells = ExerciseCatalog.findById("banded_clamshells")!!

        assertFalse(benchPress.isAccessibleWith(bodyweightOnly))
        assertTrue(gluteBridge.isAccessibleWith(bodyweightOnly))
        assertFalse(clamshells.isAccessibleWith(bodyweightOnly))
        assertTrue(clamshells.isAccessibleWith(setOf(Equipment.BODYWEIGHT, Equipment.RESISTANCE_BANDS)))

        val proposedMyGear = ExerciseCatalog.proposeExercises(
            ownedEquipment = bodyweightOnly,
            onlyMyEquipment = true,
            category = SessionCategory.RUNNERS
        )
        assertTrue(proposedMyGear.isNotEmpty())
        assertTrue(proposedMyGear.all { it.isAccessibleWith(bodyweightOnly) })
        assertTrue(proposedMyGear.first().runnerFriendly)

        val proposedAllGear = ExerciseCatalog.proposeExercises(
            ownedEquipment = bodyweightOnly,
            onlyMyEquipment = false,
            category = SessionCategory.RUNNERS,
            limit = 24
        )
        assertTrue(proposedAllGear.size > proposedMyGear.size)
    }

    @Test
    fun predefinedSessionsAreDoubledAndSplitAcrossFocusCategories() {
        val defaults = ExerciseCatalog.defaultTemplates()
        assertTrue("Expected at least 14 predefined sessions, got ${defaults.size}", defaults.size >= 14)
        assertEquals(18, defaults.size)

        val representedCategories = defaults.map { it.category }.toSet()
        assertTrue(SessionCategory.RUNNERS in representedCategories)
        assertTrue(SessionCategory.UPPER_BODY in representedCategories)
        assertTrue(SessionCategory.LOWER_BODY in representedCategories)
        assertTrue(SessionCategory.FULL_BODY in representedCategories)
        assertTrue(SessionCategory.CORE in representedCategories)
        assertTrue(SessionCategory.CONDITIONING in representedCategories)
        assertTrue(SessionCategory.MOBILITY in representedCategories)
        assertTrue(defaults.count { it.category == SessionCategory.RUNNERS } >= 4)

        val bodyweightSession = defaults.first { it.id == "tpl-runner-home-bw" }
        assertTrue(bodyweightSession.missingEquipment(setOf(Equipment.BODYWEIGHT)).isEmpty())

        val json = GymJson.encodeTemplates(defaults)
        val decoded = GymJson.decodeTemplates(json)
        assertEquals(defaults.size, decoded.size)
        assertEquals(SessionCategory.UPPER_BODY, decoded.first { it.id == "tpl-upper-push" }.category)
    }

    @Test
    fun appSettingsJsonRoundTripPreservesCheckedEquipmentAndFilter() {
        val settings = AppSettings(
            accessibleEquipment = setOf(
                Equipment.BODYWEIGHT,
                Equipment.DUMBBELLS,
                Equipment.FLAT_BENCH,
                Equipment.RESISTANCE_BANDS
            ),
            onlyShowMyEquipment = true,
            defaultWeightUnit = WeightUnit.LB
        )
        val json = GymJson.encodeSettings(settings)
        val decoded = GymJson.decodeSettings(json)
        assertEquals(settings, decoded)
    }

    @Test
    fun completedSessionJsonRoundTripPreservesWeightsAndSets() {
        val weightedEx = CompletedExerciseLog(
            exerciseId = "barbell_bench_press",
            exerciseName = "Barbell Bench Press",
            muscleGroup = "Chest",
            usesWeight = true,
            pauseAfterSeconds = 90,
            sets = listOf(
                CompletedSetLog(setNumber = 1, reps = 8, weight = 60.0, weightUnit = "kg"),
                CompletedSetLog(setNumber = 2, reps = 8, weight = 62.5, weightUnit = "kg")
            )
        )
        val bodyweightEx = CompletedExerciseLog(
            exerciseId = "forearm_plank",
            exerciseName = "Forearm Plank",
            muscleGroup = "Core",
            usesWeight = false,
            pauseAfterSeconds = 0,
            sets = listOf(
                CompletedSetLog(setNumber = 1, durationSeconds = 45, weight = null, weightUnit = null)
            )
        )
        val expectedVolume = GymFormatters.calculateTotalVolume(listOf(weightedEx, bodyweightEx))
        assertEquals(980.0, expectedVolume, 0.001)

        val session = CompletedSession(
            id = "sess-123",
            sessionTemplateId = "tpl-upper-push",
            sessionName = "Upper Body Push",
            date = "2026-12-01",
            startedAt = "2026-12-01T14:00:00",
            completedAt = "2026-12-01T14:42:15",
            durationSeconds = 2535,
            weightUnit = "kg",
            notes = "Felt strong on set 2",
            totalVolume = expectedVolume,
            exercises = listOf(weightedEx, bodyweightEx)
        )

        val json = GymJson.encodeSession(session)
        assertTrue(json.contains("\"weight\": 62.5"))
        assertTrue(json.contains("\"usesWeight\": true"))
        assertTrue(json.contains("\"Barbell Bench Press\""))

        val decoded = GymJson.decodeSession(json)
        assertEquals(session.id, decoded.id)
        assertEquals(session.date, decoded.date)
        assertEquals(2, decoded.exercises.size)
        assertEquals(62.5, decoded.exercises[0].sets[1].weight!!, 0.001)
        assertEquals("kg", decoded.exercises[0].sets[1].weightUnit)
        assertFalse(decoded.exercises[1].usesWeight)
        assertNull(decoded.exercises[1].sets[0].weight)
        assertEquals(45, decoded.exercises[1].sets[0].durationSeconds)
    }

    @Test
    fun suggestedFileNameIsCleanAndDeterministic() {
        val session = CompletedSession(
            sessionName = "Runner's Leg Strength!",
            date = "2026-12-02",
            startedAt = "2026-12-02T09:10:00",
            completedAt = "2026-12-02T09:55:30",
            durationSeconds = 2730
        )
        assertEquals("2026-12-02_runner-s-leg-strength_095530.json", GymFormatters.suggestedJsonFileName(session))
    }

    @Test
    fun templateDurationIncludesTimedPausesBetweenExercises() {
        val template = SessionTemplate(
            name = "Quick Circuit",
            category = SessionCategory.RUNNERS,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                SessionExerciseConfig(
                    exerciseId = "push_ups",
                    sets = 2,
                    isTimed = true,
                    durationSeconds = 30,
                    restBetweenSetsSeconds = 30,
                    pauseAfterExerciseSeconds = 90
                ),
                SessionExerciseConfig(
                    exerciseId = "forearm_plank",
                    sets = 2,
                    isTimed = true,
                    durationSeconds = 45,
                    restBetweenSetsSeconds = 30,
                    pauseAfterExerciseSeconds = 60
                )
            )
        )
        assertEquals(300, template.estimatedDurationSeconds())

        val json = GymJson.encodeTemplates(listOf(template))
        val parsed = GymJson.decodeTemplates(json)
        assertEquals(1, parsed.size)
        assertNotNull(parsed[0].exercises.firstOrNull())
        assertEquals(90, parsed[0].exercises[0].pauseAfterExerciseSeconds)
    }
}

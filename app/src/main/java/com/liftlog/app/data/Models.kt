package com.liftlog.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class Equipment(val label: String) {
    BARBELL("Barbell"), DUMBBELL("Dumbbell"), MACHINE("Machine"), CABLE("Cable"),
    BODYWEIGHT("Bodyweight"), KETTLEBELL("Kettlebell"), BAND("Resistance Band"),
    PLATE("Plate"), SMITH("Smith Machine"), SUSPENSION("Suspension"), OTHER("Other"), NONE("None")
}

@Serializable
enum class Muscle(val label: String) {
    CHEST("Chest"), SHOULDERS("Shoulders"), TRICEPS("Triceps"), BICEPS("Biceps"),
    FOREARMS("Forearms"), UPPER_BACK("Upper Back"), LATS("Lats"), LOWER_BACK("Lower Back"),
    TRAPS("Traps"), ABS("Abdominals"), OBLIQUES("Obliques"), QUADS("Quadriceps"),
    HAMSTRINGS("Hamstrings"), GLUTES("Glutes"), CALVES("Calves"), ADDUCTORS("Adductors"),
    ABDUCTORS("Abductors"), NECK("Neck"), CARDIO("Cardio"), FULL_BODY("Full Body"), OTHER("Other")
}

/** Groups used for the distribution chart, like the big apps do. */
enum class MuscleGroup(val label: String, val muscles: Set<Muscle>) {
    CHEST("Chest", setOf(Muscle.CHEST)),
    BACK("Back", setOf(Muscle.UPPER_BACK, Muscle.LATS, Muscle.LOWER_BACK, Muscle.TRAPS)),
    SHOULDERS("Shoulders", setOf(Muscle.SHOULDERS, Muscle.NECK)),
    ARMS("Arms", setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS)),
    LEGS("Legs", setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.CALVES, Muscle.ADDUCTORS, Muscle.ABDUCTORS)),
    CORE("Core", setOf(Muscle.ABS, Muscle.OBLIQUES));

    companion object {
        fun of(m: Muscle): MuscleGroup? = entries.firstOrNull { m in it.muscles }
    }
}

@Serializable
enum class ExerciseType(val label: String) {
    WEIGHT_REPS("Weight & Reps"),
    REPS_ONLY("Bodyweight Reps"),
    WEIGHTED_BODYWEIGHT("Weighted Bodyweight"),
    ASSISTED_BODYWEIGHT("Assisted Bodyweight"),
    DURATION("Duration"),
    DISTANCE_DURATION("Distance & Duration"),
    WEIGHT_DISTANCE("Weight & Distance");

    val hasWeight get() = this == WEIGHT_REPS || this == WEIGHTED_BODYWEIGHT || this == ASSISTED_BODYWEIGHT || this == WEIGHT_DISTANCE
    val hasReps get() = this == WEIGHT_REPS || this == REPS_ONLY || this == WEIGHTED_BODYWEIGHT || this == ASSISTED_BODYWEIGHT
    val hasDuration get() = this == DURATION || this == DISTANCE_DURATION
    val hasDistance get() = this == DISTANCE_DURATION || this == WEIGHT_DISTANCE
}

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val equipment: Equipment,
    val primary: Muscle,
    val secondary: List<Muscle> = emptyList(),
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val custom: Boolean = false,
)

@Serializable
enum class SetType(val short: String, val label: String) {
    NORMAL("", "Normal Set"), WARMUP("W", "Warm-up Set"), DROP("D", "Drop Set"), FAILURE("F", "Failure Set")
}

@Serializable
data class WorkoutSet(
    val id: String = newId(),
    val type: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
    val distanceKm: Double? = null,
    val rpe: Double? = null,
    val completed: Boolean = false,
)

@Serializable
data class WorkoutExercise(
    val id: String = newId(),
    val exerciseId: String,
    val sets: List<WorkoutSet> = listOf(WorkoutSet()),
    val notes: String = "",
    val restSec: Int? = null,
    val supersetGroup: Int? = null,
    val repMin: Int? = null,
    val repMax: Int? = null,
)

@Serializable
data class Workout(
    val id: String = newId(),
    val name: String,
    val startMs: Long,
    val endMs: Long? = null,
    val exercises: List<WorkoutExercise> = emptyList(),
    val notes: String = "",
    val routineId: String? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    /** How hard the session felt, 1..10, rated when finishing. */
    val effort: Int? = null,
    /** Set on workouts imported from Health Connect: the record's id, and the app that recorded it. */
    val externalId: String? = null,
    val source: String? = null,
    val sourcePackage: String? = null,
    /** Measured by the recording app; workouts logged here get an estimate instead. */
    val kcal: Int? = null,
    val steps: Int? = null,
)

/** Time span of a Health Connect session the user skipped or deleted, so it isn't offered again. */
@Serializable
data class SkippedSession(val startMs: Long, val endMs: Long)

@Serializable
data class ActiveWorkout(
    val workout: Workout,
    val restEndMs: Long? = null,
    val restTotalSec: Int = 0,
    /** Set id -> stopwatch start time for duration exercises. */
    val stopwatchSetId: String? = null,
    val stopwatchStartMs: Long? = null,
)

@Serializable
data class Routine(
    val id: String = newId(),
    val name: String,
    val folderId: String? = null,
    val exercises: List<WorkoutExercise> = emptyList(),
    val notes: String = "",
    val autoProgression: Boolean = false,
    val createdMs: Long = System.currentTimeMillis(),
)

@Serializable
data class RoutineFolder(val id: String = newId(), val name: String, val collapsed: Boolean = false)

@Serializable
enum class MeasureField(val label: String, val unit: String) {
    BODY_WEIGHT("Body weight", "kg"), BODY_FAT("Body fat", "%"), LEAN_MASS("Lean body mass", "kg"),
    NECK("Neck", "cm"), SHOULDERS("Shoulders", "cm"), CHEST("Chest", "cm"),
    LEFT_BICEP("Left bicep", "cm"), RIGHT_BICEP("Right bicep", "cm"),
    LEFT_FOREARM("Left forearm", "cm"), RIGHT_FOREARM("Right forearm", "cm"),
    WAIST("Waist", "cm"), ABDOMEN("Abdomen", "cm"), HIPS("Hips", "cm"),
    LEFT_THIGH("Left thigh", "cm"), RIGHT_THIGH("Right thigh", "cm"),
    LEFT_CALF("Left calf", "cm"), RIGHT_CALF("Right calf", "cm")
}

@Serializable
data class Measurement(
    val id: String = newId(),
    val dateMs: Long,
    val values: Map<MeasureField, Double> = emptyMap(),
)

@Serializable
enum class WeightUnit(val label: String) { KG("kg"), LBS("lbs") }

@Serializable
enum class DistanceUnit(val label: String) { KM("km"), MI("mi") }

@Serializable
enum class PreviousMode(val label: String) { ANY("Any workout"), SAME_ROUTINE("Same routine") }

@Serializable
data class Settings(
    val weightUnit: WeightUnit = WeightUnit.KG,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val defaultRestSec: Int = 90,
    val firstDayOfWeek: Int = java.util.Calendar.MONDAY,
    val previousMode: PreviousMode = PreviousMode.ANY,
    val keepAwake: Boolean = true,
    val plateCalculator: Boolean = true,
    val barWeightKg: Double = 20.0,
    val availablePlatesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val rpeTracking: Boolean = false,
    val inlineTimer: Boolean = true,
    val livePrNotification: Boolean = true,
    val restSound: Boolean = true,
    val restVibrate: Boolean = true,
    val warmupPercents: List<Int> = listOf(40, 60, 80),
    val warmupReps: List<Int> = listOf(10, 5, 3),
    val smartSupersetScroll: Boolean = true,
    val healthConnectSync: Boolean = false,
    /** Import sessions found in Health Connect without asking. */
    val healthAutoImport: Boolean = false,
    val hrDeviceAddress: String? = null,
    val hrDeviceName: String? = null,
)

@Serializable
data class Profile(
    val name: String = "Athlete",
    val bio: String = "",
    val weeklyGoal: Int = 3,
)

@Serializable
enum class Goal(val label: String) { STRENGTH("Build strength"), HYPERTROPHY("Build muscle"), GENERAL("General fitness") }

@Serializable
enum class Level(val label: String) { BEGINNER("Beginner"), INTERMEDIATE("Intermediate"), ADVANCED("Advanced") }

@Serializable
enum class EquipmentAccess(val label: String) { FULL_GYM("Full gym"), DUMBBELLS("Dumbbells only"), BODYWEIGHT("Bodyweight / home") }

@Serializable
data class Program(
    val id: String = newId(),
    val name: String,
    val goal: Goal,
    val level: Level,
    val daysPerWeek: Int,
    val equipment: EquipmentAccess,
    val folderId: String,
    val routineIds: List<String>,
    val createdMs: Long = System.currentTimeMillis(),
)

@Serializable
data class AppData(
    val version: Int = 1,
    val customExercises: List<Exercise> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val folders: List<RoutineFolder> = emptyList(),
    val measurements: List<Measurement> = emptyList(),
    val settings: Settings = Settings(),
    val profile: Profile = Profile(),
    val active: ActiveWorkout? = null,
    val program: Program? = null,
    /** Exercise id -> user notes / how-to notes. */
    val exerciseNotes: Map<String, String> = emptyMap(),
    val skippedSessions: List<SkippedSession> = emptyList(),
)

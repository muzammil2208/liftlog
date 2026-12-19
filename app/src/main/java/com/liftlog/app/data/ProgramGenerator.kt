package com.liftlog.app.data

/**
 * Builds a personalised program: a split matched to days per week, exercises matched to the
 * equipment available, and set/rep schemes matched to the goal and level. Every routine has
 * rep ranges and auto-progression on, so weights go up once you hit the top of the range.
 */
object ProgramGenerator {

    private enum class Slot(val gym: String, val db: String, val bw: String) {
        SQUAT("squat_barbell", "goblet_squat", "squat_bodyweight"),
        HINGE("romanian_deadlift_barbell", "romanian_deadlift_dumbbell", "glute_bridge"),
        DEADLIFT("deadlift_barbell", "romanian_deadlift_dumbbell", "back_extension"),
        H_PUSH("bench_press_barbell", "bench_press_dumbbell", "push_up"),
        INCLINE("incline_bench_press_dumbbell", "incline_bench_press_dumbbell", "decline_push_up"),
        V_PUSH("overhead_press_barbell", "seated_overhead_press_dumbbell", "pike_push_up"),
        H_PULL("bent_over_row_barbell", "dumbbell_row", "inverted_row"),
        V_PULL("lat_pulldown_cable", "pull_up", "pull_up"),
        LATERAL("lateral_raise_cable", "lateral_raise_dumbbell", "pike_push_up"),
        BICEPS("ez_bar_biceps_curl", "bicep_curl_dumbbell", "chin_up"),
        HAMMER("hammer_curl_cable", "hammer_curl_dumbbell", "chin_up"),
        TRICEPS("triceps_rope_pushdown", "overhead_triceps_extension_dumbbell", "diamond_push_up"),
        QUAD_ISO("leg_extension_machine", "bulgarian_split_squat", "lunge_bodyweight"),
        HAM_ISO("seated_leg_curl_machine", "single_leg_romanian_deadlift_dumbbell", "nordic_hamstring_curl"),
        LEG_PRESS("leg_press_machine", "walking_lunge_dumbbell", "lunge_bodyweight"),
        GLUTE("hip_thrust_barbell", "glute_bridge", "glute_bridge"),
        CALVES("standing_calf_raise_machine", "standing_calf_raise_dumbbell", "calf_raise_bodyweight"),
        CORE("hanging_leg_raise", "lying_leg_raise", "lying_leg_raise"),
        FLY("cable_fly_crossovers", "chest_fly_dumbbell", "push_up"),
        REAR_DELT("face_pull", "reverse_fly_dumbbell", "superman"),
        SHRUG("shrug_dumbbell", "shrug_dumbbell", "superman");

        fun pick(e: EquipmentAccess) = when (e) { EquipmentAccess.FULL_GYM -> gym; EquipmentAccess.DUMBBELLS -> db; EquipmentAccess.BODYWEIGHT -> bw }
    }

    private data class Day(val name: String, val slots: List<Slot>)

    private val fullA = Day("Full Body A", listOf(Slot.SQUAT, Slot.H_PUSH, Slot.H_PULL, Slot.V_PUSH, Slot.HAM_ISO, Slot.CORE))
    private val fullB = Day("Full Body B", listOf(Slot.DEADLIFT, Slot.INCLINE, Slot.V_PULL, Slot.LATERAL, Slot.BICEPS, Slot.TRICEPS))
    private val fullC = Day("Full Body C", listOf(Slot.LEG_PRESS, Slot.H_PUSH, Slot.H_PULL, Slot.GLUTE, Slot.CALVES, Slot.REAR_DELT))
    private val upperA = Day("Upper A", listOf(Slot.H_PUSH, Slot.H_PULL, Slot.V_PUSH, Slot.V_PULL, Slot.BICEPS, Slot.TRICEPS))
    private val lowerA = Day("Lower A", listOf(Slot.SQUAT, Slot.HINGE, Slot.QUAD_ISO, Slot.HAM_ISO, Slot.CALVES, Slot.CORE))
    private val upperB = Day("Upper B", listOf(Slot.INCLINE, Slot.V_PULL, Slot.H_PULL, Slot.LATERAL, Slot.FLY, Slot.REAR_DELT))
    private val lowerB = Day("Lower B", listOf(Slot.DEADLIFT, Slot.LEG_PRESS, Slot.GLUTE, Slot.HAM_ISO, Slot.CALVES, Slot.CORE))
    private val push = Day("Push", listOf(Slot.H_PUSH, Slot.INCLINE, Slot.V_PUSH, Slot.LATERAL, Slot.FLY, Slot.TRICEPS))
    private val pull = Day("Pull", listOf(Slot.V_PULL, Slot.H_PULL, Slot.REAR_DELT, Slot.SHRUG, Slot.BICEPS, Slot.HAMMER))
    private val legs = Day("Legs", listOf(Slot.SQUAT, Slot.HINGE, Slot.LEG_PRESS, Slot.HAM_ISO, Slot.QUAD_ISO, Slot.CALVES))

    private fun split(days: Int): Pair<String, List<Day>> = when (days) {
        2 -> "Full Body" to listOf(fullA, fullB)
        3 -> "Full Body" to listOf(fullA, fullB, fullC)
        4 -> "Upper / Lower" to listOf(upperA, lowerA, upperB, lowerB)
        5 -> "Push Pull Legs + Upper Lower" to listOf(push, pull, legs, upperA, lowerA)
        else -> "Push Pull Legs x2" to listOf(push.copy(name = "Push A"), pull.copy(name = "Pull A"), legs.copy(name = "Legs A"),
            Day("Push B", listOf(Slot.V_PUSH, Slot.INCLINE, Slot.H_PUSH, Slot.LATERAL, Slot.REAR_DELT, Slot.TRICEPS)),
            Day("Pull B", listOf(Slot.H_PULL, Slot.V_PULL, Slot.REAR_DELT, Slot.BICEPS, Slot.HAMMER, Slot.CORE)),
            Day("Legs B", listOf(Slot.DEADLIFT, Slot.LEG_PRESS, Slot.GLUTE, Slot.QUAD_ISO, Slot.HAM_ISO, Slot.CALVES)))
    }

    private data class Scheme(val sets: Int, val min: Int, val max: Int, val rest: Int)

    private fun scheme(goal: Goal, level: Level, compound: Boolean): Scheme {
        val base = when (goal) {
            Goal.STRENGTH -> if (compound) Scheme(5, 3, 5, 180) else Scheme(3, 8, 10, 90)
            Goal.HYPERTROPHY -> if (compound) Scheme(4, 6, 10, 150) else Scheme(3, 10, 15, 75)
            Goal.GENERAL -> if (compound) Scheme(3, 8, 12, 120) else Scheme(3, 12, 15, 60)
        }
        val sets = when (level) {
            Level.BEGINNER -> (base.sets - 1).coerceAtLeast(2)
            Level.INTERMEDIATE -> base.sets
            Level.ADVANCED -> base.sets + if (compound) 0 else 1
        }
        return base.copy(sets = sets)
    }

    fun generate(goal: Goal, level: Level, days: Int, eq: EquipmentAccess): Triple<Program, RoutineFolder, List<Routine>> {
        val (splitName, dayList) = split(days.coerceIn(2, 6))
        val folder = RoutineFolder(name = "Coach · $splitName")
        val routines = dayList.map { day ->
            val slots = if (level == Level.BEGINNER) day.slots.take(5) else day.slots
            val seen = HashSet<String>()
            val exercises = slots.mapIndexedNotNull { i, slot ->
                val exId = slot.pick(eq)
                if (!seen.add(exId)) return@mapIndexedNotNull null
                val ex = ExerciseLibrary.byId[exId] ?: return@mapIndexedNotNull null
                val sc = scheme(goal, level, compound = i < 2)
                val isBodyweight = !ex.type.hasWeight
                val min = if (isBodyweight) maxOf(sc.min, 8) else sc.min
                val max = if (isBodyweight) maxOf(sc.max, 15) else sc.max
                WorkoutExercise(
                    exerciseId = exId, restSec = sc.rest, repMin = min, repMax = max,
                    sets = List(sc.sets) { WorkoutSet(reps = min) },
                )
            }
            Routine(name = day.name, folderId = folder.id, exercises = exercises, autoProgression = true,
                notes = "${goal.label} · ${level.label}. Hit the top of the rep range on every set and the weight goes up next time.")
        }
        val program = Program(
            name = "$splitName · ${goal.label}", goal = goal, level = level, daysPerWeek = days, equipment = eq,
            folderId = folder.id, routineIds = routines.map { it.id }
        )
        return Triple(program, folder, routines)
    }
}

package com.vibetraining.assistant.gym.data

import com.vibetraining.assistant.R

object ExerciseCatalog {

    val all: List<Exercise> = listOf(
        Exercise(
            id = "barbell_bench_press",
            name = "Barbell Bench Press",
            muscleGroup = MuscleGroup.CHEST,
            secondaryMuscles = listOf("Triceps", "Front Deltoids"),
            equipment = "Barbell & Flat Bench",
            requiredEquipment = setOf(Equipment.BARBELL, Equipment.FLAT_BENCH),
            usesWeight = true,
            defaultSets = 4,
            defaultReps = 8,
            defaultWeightKg = 60.0,
            imageRes = R.drawable.ex_bench_press,
            summary = "Foundational horizontal press for upper-body strength and chest development.",
            instructions = listOf(
                "Lie flat on the bench with eyes directly beneath the bar and feet planted firmly on the floor.",
                "Retract your shoulder blades into the bench and grip the bar slightly wider than shoulder-width.",
                "Unrack the bar over your chest, brace your core, and lower it with control to your mid-chest.",
                "Drive the bar back up in a slight diagonal arc until your elbows lock out smoothly."
            ),
            tips = listOf(
                "Keep your elbows at a ~45-degree angle to your torso rather than flared straight out.",
                "Maintain slight natural arch in your lower back while keeping glutes on the bench."
            )
        ),
        Exercise(
            id = "incline_dumbbell_press",
            name = "Incline Dumbbell Press",
            muscleGroup = MuscleGroup.CHEST,
            secondaryMuscles = listOf("Upper Chest", "Front Deltoids", "Triceps"),
            equipment = "Dumbbells & Adjustable Bench",
            requiredEquipment = setOf(Equipment.DUMBBELLS, Equipment.ADJUSTABLE_BENCH),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 20.0,
            imageRes = R.drawable.ex_incline_db_press,
            summary = "Targets the clavicular upper chest with independent arm stabilization.",
            instructions = listOf(
                "Set the bench to a 30-to-45 degree incline and sit back with a dumbbell resting on each thigh.",
                "Kick the dumbbells up to shoulder level with palms facing forward and wrists stacked over elbows.",
                "Press both dumbbells upward and slightly inward until arms are fully extended over your upper chest.",
                "Lower slowly until you feel a deep stretch across the upper pecs, then repeat."
            ),
            tips = listOf(
                "Avoid clanking the dumbbells together at the top so tension stays on your chest.",
                "Use a 30-degree incline to emphasize upper chest over front shoulders."
            )
        ),
        Exercise(
            id = "push_ups",
            name = "Push-Ups",
            muscleGroup = MuscleGroup.CHEST,
            secondaryMuscles = listOf("Triceps", "Core", "Shoulders"),
            equipment = "Bodyweight",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 15,
            imageRes = R.drawable.ex_pushups,
            summary = "Classic bodyweight pressing movement building chest, triceps, and core stability.",
            instructions = listOf(
                "Start in a high plank with hands just outside shoulder-width and body in a straight line.",
                "Brace your abs and squeeze your glutes so your hips do not sag.",
                "Lower your chest toward the floor while keeping elbows angled back at roughly 45 degrees.",
                "Press powerfully through the palms back to full arm extension."
            ),
            tips = listOf(
                "Keep your gaze slightly ahead of your hands to maintain neutral neck alignment.",
                "Control the descent for 2 seconds on every rep."
            )
        ),
        Exercise(
            id = "barbell_back_squat",
            name = "Barbell Back Squat",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Hamstrings", "Core"),
            equipment = "Barbell & Squat Rack",
            requiredEquipment = setOf(Equipment.BARBELL, Equipment.SQUAT_RACK),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 4,
            defaultReps = 8,
            defaultWeightKg = 80.0,
            imageRes = R.drawable.ex_barbell_squat,
            summary = "King of lower-body compound lifts for quadriceps, glutes, and total-body strength.",
            instructions = listOf(
                "Position the barbell evenly across your upper traps, step back, and set feet shoulder-width apart.",
                "Take a deep breath into your core, brace tight, and sit hips back while bending knees.",
                "Descend until your hip crease reaches at least parallel with your knees, keeping chest proud.",
                "Drive evenly through mid-foot and heels to stand tall and lock out hips."
            ),
            tips = listOf(
                "Track your knees in line with your toes throughout the ascent and descent.",
                "Keep your heels flat on the floor—avoid shifting weight onto your toes."
            )
        ),
        Exercise(
            id = "romanian_deadlift",
            name = "Romanian Deadlift",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Hamstrings", "Glutes", "Lower Back"),
            equipment = "Barbell",
            requiredEquipment = setOf(Equipment.BARBELL),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 60.0,
            imageRes = R.drawable.ex_romanian_deadlift,
            summary = "Posterior-chain hip hinge targeting hamstrings and glutes under deep stretch.",
            instructions = listOf(
                "Stand tall holding a barbell with an overhand grip at hip level, feet hip-width apart.",
                "Unlock your knees slightly and push your hips straight backward while keeping your spine neutral.",
                "Slide the bar closely down your thighs and shins until you feel a strong hamstring stretch.",
                "Drive hips forward and squeeze glutes to return to upright standing."
            ),
            tips = listOf(
                "Keep the bar dragging close to your legs the entire rep.",
                "Stop descending as soon as your hips stop moving backward—do not round your lower back."
            )
        ),
        Exercise(
            id = "dumbbell_lunges",
            name = "Dumbbell Lunges",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Hamstrings", "Calves"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 15.0,
            imageRes = R.drawable.ex_dumbbell_lunges,
            summary = "Unilateral lower-body exercise that builds balanced leg strength and hip stability.",
            instructions = listOf(
                "Hold a dumbbell in each hand at your sides and stand upright with braced core.",
                "Step forward with one leg and lower your hips until both knees reach roughly 90 degrees.",
                "Keep your front knee stacked over your ankle and your torso tall.",
                "Push forcefully through the front heel to return to start, then alternate legs."
            ),
            tips = listOf(
                "Take a long enough stride so your front heel stays planted solidly on the floor.",
                "Let your back knee lightly hover just above the ground without slamming."
            )
        ),
        Exercise(
            id = "bulgarian_split_squat",
            name = "Bulgarian Split Squat",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Hip Stabilizers", "Core"),
            equipment = "Dumbbells & Flat Bench",
            requiredEquipment = setOf(Equipment.DUMBBELLS, Equipment.FLAT_BENCH),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 14.0,
            imageRes = R.drawable.ex_bulgarian_split_squat,
            summary = "Elite single-leg strength builder for runners, boosting stride power and knee stability.",
            instructions = listOf(
                "Stand two feet in front of a bench holding dumbbells and place the top of one foot behind you on the bench.",
                "Brace your core with a slight forward torso lean and lower your back knee toward the floor.",
                "Descend until your front thigh is parallel to the ground while keeping your front knee tracking over toes.",
                "Drive powerfully through the front mid-foot to stand back up; complete all reps then switch legs."
            ),
            tips = listOf(
                "Most of your weight (~85%) should stay on the front working leg.",
                "Lean your torso slightly forward to recruit more glutes and protect the knee."
            )
        ),
        Exercise(
            id = "single_leg_rdl",
            name = "Single-Leg Romanian Deadlift",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Hamstrings", "Glutes", "Ankle Stabilizers"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 12.0,
            imageRes = R.drawable.ex_single_leg_rdl,
            summary = "Essential runner hamstring & balance drill reinforcing single-leg propulsion and hip control.",
            instructions = listOf(
                "Hold a dumbbell in one or both hands and shift your weight onto your standing leg with a soft knee.",
                "Hinge smoothly at the hips, extending your free leg straight back until torso and back leg form a T.",
                "Keep your hips level and square toward the floor as the weight travels down in front of your shin.",
                "Squeeze your standing glute and hamstring to drive hips forward back to tall standing."
            ),
            tips = listOf(
                "Do not let your back hip rotate open toward the ceiling—keep belt buckle pointing down.",
                "Focus your gaze on a fixed spot on the floor to lock in ankle balance."
            )
        ),
        Exercise(
            id = "box_step_ups",
            name = "Box Step-Ups",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Quadriceps", "Calves"),
            equipment = "Plyo Box / Step & Dumbbells",
            requiredEquipment = setOf(Equipment.PLYO_BOX, Equipment.DUMBBELLS),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 10.0,
            imageRes = R.drawable.ex_box_step_ups,
            summary = "Running-specific unilateral knee-drive drill developing uphill power and hip extension.",
            instructions = listOf(
                "Stand facing a sturdy box or bench at knee height, holding dumbbells at your sides.",
                "Place your entire working foot firmly on top of the box and lean slightly over it.",
                "Drive straight up through the elevated heel without pushing off the back foot, finishing tall.",
                "Lower back down slowly with control for 2 seconds before repeating."
            ),
            tips = listOf(
                "Avoid bouncing off the bottom foot—let the elevated leg do all the lifting.",
                "Keep your elevated knee aligned directly over your second toe without caving inward."
            )
        ),
        Exercise(
            id = "single_leg_calf_raises",
            name = "Single-Leg Calf Raises",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Gastrocnemius", "Soleus", "Achilles Tendon"),
            equipment = "Bodyweight / Step",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 15,
            defaultWeightKg = 0.0,
            imageRes = R.drawable.ex_single_leg_calf_raises,
            summary = "Builds resilient calves and Achilles tendons to absorb running impact and sharpen toe-off.",
            instructions = listOf(
                "Stand on one foot on a flat floor or the edge of a raised step, lightly touching a wall for balance.",
                "Lower your heel slowly into a full stretch (below the step if elevated).",
                "Press powerfully up onto the ball of your foot as high as possible, pausing 1 second at the top.",
                "Lower under a controlled 3-second tempo; complete all reps on one side then switch."
            ),
            tips = listOf(
                "Hold a single dumbbell in one hand if you want added progressive overload (or set weight to 0 for bodyweight).",
                "Push evenly through the big-toe mound rather than rolling onto the outer edge of your foot."
            )
        ),
        Exercise(
            id = "glute_bridge",
            name = "Glute Bridge",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Hamstrings", "Lower Core"),
            equipment = "Bodyweight & Mat",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 15,
            imageRes = R.drawable.ex_glute_bridge,
            summary = "Activates sleepy glutes and strengthens hip extension for stronger, injury-free running form.",
            instructions = listOf(
                "Lie on your back with knees bent, feet flat hip-width apart roughly a hand-length from your glutes.",
                "Brace your abs lightly and press through your heels to lift hips upward.",
                "Pause for 2 seconds at the top when shoulders, hips, and knees form a straight diagonal line.",
                "Lower your hips smoothly back to the mat without arching your lower back."
            ),
            tips = listOf(
                "Squeeze glutes hard at the top rather than hyperextending your lower spine.",
                "Lift one leg off the floor for a tougher single-leg runner progression."
            )
        ),
        Exercise(
            id = "banded_clamshells",
            name = "Banded Clamshells",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Gluteus Medius", "Outer Hips"),
            equipment = "Resistance Band & Mat",
            requiredEquipment = setOf(Equipment.RESISTANCE_BANDS),
            runnerFriendly = true,
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 15,
            imageRes = R.drawable.ex_banded_clamshells,
            summary = "Targeted lateral hip stability exercise that helps prevent runner's knee and hip drop.",
            instructions = listOf(
                "Loop a mini resistance band just above both knees and lie on your side with hips and knees bent at 45 degrees.",
                "Stack your hips vertically and keep your ankles and feet glued together.",
                "Open your top knee upward against the band resistance using your outer glute.",
                "Pause briefly at peak tension, then slowly close the knee back down; switch sides after each set."
            ),
            tips = listOf(
                "Keep your top hip stacked forward—do not roll backward onto your glute to fake extra height.",
                "Move slowly and feel the burn specifically in the upper-outer pocket of your hip."
            )
        ),
        Exercise(
            id = "lat_pulldown",
            name = "Lat Pulldown",
            muscleGroup = MuscleGroup.BACK,
            secondaryMuscles = listOf("Biceps", "Rhomboids", "Rear Delts"),
            equipment = "Cable Machine",
            requiredEquipment = setOf(Equipment.CABLE_MACHINE),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 50.0,
            imageRes = R.drawable.ex_lat_pulldown,
            summary = "Vertical pulling staple that widens the lats and strengthens the upper back.",
            instructions = listOf(
                "Adjust the thigh pad snugly over your legs and grasp the wide bar outside shoulder-width.",
                "Lean back slightly (~15 degrees), depress your shoulder blades, and lift your chest.",
                "Pull the bar smoothly down toward your upper chest by driving elbows toward your ribs.",
                "Pause briefly at the bottom, then extend arms fully back up under control."
            ),
            tips = listOf(
                "Think of pulling through your elbows rather than curling with your hands.",
                "Avoid excessive swinging or leaning far back to heave the weight."
            )
        ),
        Exercise(
            id = "barbell_row",
            name = "Bent-Over Barbell Row",
            muscleGroup = MuscleGroup.BACK,
            secondaryMuscles = listOf("Lats", "Rhomboids", "Biceps", "Lower Back"),
            equipment = "Barbell",
            requiredEquipment = setOf(Equipment.BARBELL),
            usesWeight = true,
            defaultSets = 4,
            defaultReps = 8,
            defaultWeightKg = 55.0,
            imageRes = R.drawable.ex_barbell_row,
            summary = "Heavy horizontal pull for building a thick, powerful mid-back and lats.",
            instructions = listOf(
                "Stand with feet hip-width apart holding the barbell with an overhand shoulder-width grip.",
                "Hinge at the hips to roughly 45 degrees with knees softly bent and back flat.",
                "Row the barbell cleanly up toward your lower ribcage/upper stomach, squeezing shoulder blades.",
                "Lower the bar all the way back to full arm stretch without letting your torso bob."
            ),
            tips = listOf(
                "Keep your neck neutral by looking at the floor a few feet ahead of you.",
                "Brace your abs throughout to keep your lower back locked flat."
            )
        ),
        Exercise(
            id = "pull_ups",
            name = "Pull-Ups",
            muscleGroup = MuscleGroup.BACK,
            secondaryMuscles = listOf("Biceps", "Forearms", "Core"),
            equipment = "Pull-Up Bar",
            requiredEquipment = setOf(Equipment.PULL_UP_BAR),
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 8,
            imageRes = R.drawable.ex_pullups,
            summary = "Gold-standard bodyweight upper-body pull for lat width and relative strength.",
            instructions = listOf(
                "Grip the bar with palms facing away slightly wider than shoulder-width and hang fully.",
                "Engage your shoulder blades downward and brace your core with legs slightly crossed or straight.",
                "Pull your chest toward the bar until your chin clears over the top.",
                "Lower slowly with full control back to a complete dead hang."
            ),
            tips = listOf(
                "Avoid kipping or kicking your legs to generate momentum.",
                "Use a resistance band if needed to hit full range of motion cleanly."
            )
        ),
        Exercise(
            id = "overhead_press",
            name = "Overhead Shoulder Press",
            muscleGroup = MuscleGroup.SHOULDERS,
            secondaryMuscles = listOf("Triceps", "Upper Chest", "Core"),
            equipment = "Barbell",
            requiredEquipment = setOf(Equipment.BARBELL),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 8,
            defaultWeightKg = 40.0,
            imageRes = R.drawable.ex_overhead_press,
            summary = "Strict vertical press developing strong shoulders, triceps, and core stability.",
            instructions = listOf(
                "Hold the barbell at collarbone height just outside shoulder-width, forearms vertical.",
                "Squeeze your glutes and brace your abs tight to lock your ribcage down.",
                "Press the bar straight overhead, moving your chin slightly back so the bar travels vertically.",
                "Lock out arms overhead with biceps near ears, then lower smoothly back to collarbone."
            ),
            tips = listOf(
                "Do not hyperextend your lower back—keep glutes squeezed hard.",
                "Push your head slightly forward ('through the window') once the bar clears your forehead."
            )
        ),
        Exercise(
            id = "lateral_raises",
            name = "Dumbbell Lateral Raises",
            muscleGroup = MuscleGroup.SHOULDERS,
            secondaryMuscles = listOf("Upper Traps"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 8.0,
            imageRes = R.drawable.ex_lateral_raises,
            summary = "Precision isolation movement targeting the side deltoids for shoulder width.",
            instructions = listOf(
                "Stand upright holding dumbbells at your sides with a slight soft bend in both elbows.",
                "Raise both arms out to the sides in a wide arc until dumbbells reach shoulder height.",
                "Lead with your elbows and pause briefly at parallel.",
                "Lower the dumbbells slowly back down to resist gravity on every rep."
            ),
            tips = listOf(
                "Keep your traps relaxed—avoid shrugging your shoulders toward your ears.",
                "Angle arms ~15 degrees forward of your torso for joint-friendly alignment."
            )
        ),
        Exercise(
            id = "bicep_curls",
            name = "Dumbbell Bicep Curls",
            muscleGroup = MuscleGroup.ARMS,
            secondaryMuscles = listOf("Forearms", "Brachialis"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 12.0,
            imageRes = R.drawable.ex_bicep_curls,
            summary = "Direct arm-flexor builder focusing on bicep peak and forearm control.",
            instructions = listOf(
                "Stand tall holding dumbbells at your sides with palms facing forward.",
                "Pin your upper arms and elbows close to your torso without letting them drift forward.",
                "Curl the weights up toward your shoulders, squeezing your biceps hard at the top.",
                "Lower slowly to full elbow extension before starting the next rep."
            ),
            tips = listOf(
                "Avoid swinging your lower back to lift heavier weights.",
                "Keep wrists straight and firm throughout the curl."
            )
        ),
        Exercise(
            id = "tricep_pushdown",
            name = "Cable Tricep Pushdown",
            muscleGroup = MuscleGroup.ARMS,
            secondaryMuscles = listOf("Forearms"),
            equipment = "Cable Machine & Rope",
            requiredEquipment = setOf(Equipment.CABLE_MACHINE),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 25.0,
            imageRes = R.drawable.ex_tricep_pushdown,
            summary = "Constant-tension cable isolation exercise for all three heads of the triceps.",
            instructions = listOf(
                "Attach a rope or straight bar to a high cable pulley and stand with a slight forward lean.",
                "Tuck your elbows tight against your ribs with forearms parallel to the floor.",
                "Extend your elbows downward until arms are completely straight, splitting the rope ends outward.",
                "Control the weight back up to 90 degrees without letting your elbows lift."
            ),
            tips = listOf(
                "Only your forearms should move—keep shoulders and upper arms frozen in place.",
                "Hold a 1-second squeeze at full lockout for maximum tricep activation."
            )
        ),
        Exercise(
            id = "forearm_plank",
            name = "Forearm Plank",
            muscleGroup = MuscleGroup.CORE,
            secondaryMuscles = listOf("Shoulders", "Glutes", "Lower Back"),
            equipment = "Bodyweight & Mat",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = false,
            isTimedByDefault = true,
            defaultSets = 3,
            defaultReps = 1,
            defaultDurationSeconds = 45,
            imageRes = R.drawable.ex_plank,
            summary = "Isometric anti-extension hold building deep abdominal endurance and spinal stability.",
            instructions = listOf(
                "Place forearms flat on the mat with elbows directly beneath your shoulders.",
                "Extend your legs behind you onto your toes so your body forms a straight diagonal line.",
                "Tuck your pelvis slightly, brace your abs hard, and squeeze your glutes and quads.",
                "Breathe steadily through your nose while holding the alignment for the full timer."
            ),
            tips = listOf(
                "Do not let your hips sag toward the floor or pike upward.",
                "Actively pull elbows toward your toes to ramp up core tension."
            )
        ),
        Exercise(
            id = "side_plank",
            name = "Side Plank",
            muscleGroup = MuscleGroup.CORE,
            secondaryMuscles = listOf("Obliques", "Gluteus Medius", "Shoulders"),
            equipment = "Bodyweight & Mat",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = false,
            isTimedByDefault = true,
            defaultSets = 3,
            defaultReps = 1,
            defaultDurationSeconds = 35,
            imageRes = R.drawable.ex_side_plank,
            summary = "Lateral core & hip hold that stops pelvic drop during single-leg running stance.",
            instructions = listOf(
                "Lie on your side and prop yourself up on your bottom forearm with elbow stacked directly under shoulder.",
                "Stack both feet (or stagger them for balance) and lift your hips into a rigid straight line.",
                "Keep your chest open, neck long, and top hand on your hip or extended toward the ceiling.",
                "Hold steadily for the timer, then repeat on the opposite side."
            ),
            tips = listOf(
                "Prevent your hips from drifting backward or sagging toward the floor.",
                "Squeeze your bottom glute to fire up lateral hip stability."
            )
        ),
        Exercise(
            id = "dead_bug",
            name = "Dead Bug",
            muscleGroup = MuscleGroup.CORE,
            secondaryMuscles = listOf("Deep Transverse Abs", "Hip Flexors"),
            equipment = "Bodyweight & Mat",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 12,
            imageRes = R.drawable.ex_dead_bug,
            summary = "Opposite-arm and leg core drill mirroring running stride coordination while protecting the spine.",
            instructions = listOf(
                "Lie flat on your back with arms reaching straight up and knees bent at 90 degrees over your hips.",
                "Press your lower back firmly into the mat so there is zero gap beneath your lumbar spine.",
                "Slowly extend your right arm overhead and left leg straight out just above the floor while exhaling.",
                "Return smoothly to tabletop and alternate to the opposite arm and leg."
            ),
            tips = listOf(
                "Move slowly and deliberately—stop lowering your leg if your lower back starts to arch off the mat.",
                "Exhale long and steady through pursed lips as you extend."
            )
        ),
        Exercise(
            id = "hanging_leg_raises",
            name = "Hanging Leg Raises",
            muscleGroup = MuscleGroup.CORE,
            secondaryMuscles = listOf("Hip Flexors", "Forearms"),
            equipment = "Pull-Up Bar",
            requiredEquipment = setOf(Equipment.PULL_UP_BAR),
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 12,
            imageRes = R.drawable.ex_hanging_leg_raises,
            summary = "High-intensity hanging core exercise targeting lower abs and grip strength.",
            instructions = listOf(
                "Hang from a pull-up bar with a shoulder-width overhand grip and steady torso.",
                "Engage your core and curl your pelvis upward as you raise your straight legs to 90 degrees.",
                "Pause briefly at the top without swinging backward.",
                "Lower your legs slowly and stop all momentum before beginning the next rep."
            ),
            tips = listOf(
                "Bend your knees slightly if straight legs cause lower-back arching.",
                "Focus on curling your tailbone upward rather than merely swinging your legs."
            )
        ),
        Exercise(
            id = "kettlebell_swings",
            name = "Kettlebell Swings",
            muscleGroup = MuscleGroup.FULL_BODY,
            secondaryMuscles = listOf("Glutes", "Hamstrings", "Core", "Upper Back"),
            equipment = "Kettlebell",
            requiredEquipment = setOf(Equipment.KETTLEBELL),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 15,
            defaultWeightKg = 16.0,
            imageRes = R.drawable.ex_kettlebell_swings,
            summary = "Explosive hip-hinge conditioning drill combining posterior power and cardio.",
            instructions = listOf(
                "Stand with feet slightly wider than shoulder-width, holding the kettlebell with both hands.",
                "Hinge at the hips and hike the kettlebell back high between your thighs with a flat back.",
                "Snap your hips forward explosively to propel the kettlebell to chest height with straight arms.",
                "Let the kettlebell fall naturally back between your legs as you re-hinge smoothly."
            ),
            tips = listOf(
                "Power comes from your hips snapping, NOT from lifting with your shoulders.",
                "Stand tall like a plank at the top—do not lean backward."
            )
        ),
        Exercise(
            id = "dumbbell_chest_fly",
            name = "Dumbbell Chest Fly",
            muscleGroup = MuscleGroup.CHEST,
            secondaryMuscles = listOf("Front Deltoids", "Biceps"),
            equipment = "Dumbbells & Flat Bench",
            requiredEquipment = setOf(Equipment.DUMBBELLS, Equipment.FLAT_BENCH),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 12.0,
            imageRes = R.drawable.ex_dumbbell_fly,
            summary = "Deep-stretch chest isolation movement emphasizing pectoral contraction across the torso.",
            instructions = listOf(
                "Lie flat on a bench holding a pair of dumbbells directly above your chest with palms facing each other.",
                "Maintain a slight soft bend in both elbows and open your arms wide in a smooth arc.",
                "Lower until you feel a comfortable stretch across your chest at shoulder level.",
                "Squeeze your pecs to bring the dumbbells back together over your sternum."
            ),
            tips = listOf(
                "Keep the elbow angle fixed throughout—imagine hugging a large tree.",
                "Do not let the dumbbells drop below shoulder height to protect your shoulder joints."
            )
        ),
        Exercise(
            id = "incline_dumbbell_row",
            name = "Chest-Supported Incline Row",
            muscleGroup = MuscleGroup.BACK,
            secondaryMuscles = listOf("Rhomboids", "Rear Deltoids", "Biceps"),
            equipment = "Dumbbells & Adjustable Bench",
            requiredEquipment = setOf(Equipment.DUMBBELLS, Equipment.ADJUSTABLE_BENCH),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 16.0,
            imageRes = R.drawable.ex_incline_db_row,
            summary = "Strict upper-back row supported by an inclined bench to eliminate lower-back momentum.",
            instructions = listOf(
                "Set an adjustable bench to a 30-to-45 degree incline and lie chest-down with feet braced behind you.",
                "Hold a dumbbell in each hand with arms hanging straight down beneath your shoulders.",
                "Drive your elbows back toward your hips while squeezing your shoulder blades together.",
                "Pause 1 second at the top, then lower the dumbbells slowly to full stretch."
            ),
            tips = listOf(
                "Keep your chest pressed against the pad—avoid lifting your torso to swing heavier weight.",
                "Pull slightly back toward your pockets rather than straight up to your armpits."
            )
        ),
        Exercise(
            id = "seated_cable_row",
            name = "Seated Cable Row",
            muscleGroup = MuscleGroup.BACK,
            secondaryMuscles = listOf("Lats", "Mid-Traps", "Biceps"),
            equipment = "Cable Machine",
            requiredEquipment = setOf(Equipment.CABLE_MACHINE),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 45.0,
            imageRes = R.drawable.ex_seated_cable_row,
            summary = "Constant-tension horizontal pull building mid-back density and upright posture.",
            instructions = listOf(
                "Sit tall on the cable row bench with knees softly bent and feet planted firmly on the footplates.",
                "Grasp the V-handle with a neutral grip and sit upright with chest proud.",
                "Pull the handle cleanly into your lower ribcage while retracting your shoulder blades.",
                "Extend your arms forward under control without rounding your lower back."
            ),
            tips = listOf(
                "Keep your torso mostly stationary—avoid rocking far backward on every rep.",
                "Depress your shoulders away from your ears before initiating each pull."
            )
        ),
        Exercise(
            id = "goblet_squat",
            name = "Dumbbell Goblet Squat",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Core", "Upper Back"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 16.0,
            imageRes = R.drawable.ex_goblet_squat,
            summary = "Front-loaded squat promoting upright torso posture, deep hip mobility, and quad strength.",
            instructions = listOf(
                "Hold a single dumbbell vertically against your upper chest by cupping the top plate with both hands.",
                "Set your feet slightly wider than shoulder-width with toes turned slightly outward.",
                "Sit straight down between your knees while keeping elbows tucked inside your thighs.",
                "Drive firmly through mid-foot and heels to stand tall and lock out hips."
            ),
            tips = listOf(
                "Keep the dumbbell glued close to your chest so your torso stays tall and braced.",
                "Great runner strength staple requiring only a single dumbbell."
            )
        ),
        Exercise(
            id = "barbell_hip_thrust",
            name = "Barbell Hip Thrust",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Glutes", "Hamstrings", "Core"),
            equipment = "Barbell & Flat Bench",
            requiredEquipment = setOf(Equipment.BARBELL, Equipment.FLAT_BENCH),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 4,
            defaultReps = 10,
            defaultWeightKg = 70.0,
            imageRes = R.drawable.ex_hip_thrust,
            summary = "Maximum horizontal hip-extension lift for explosive glute strength and sprint drive.",
            instructions = listOf(
                "Sit on the floor with your upper shoulder blades resting against a flat bench and a padded barbell across your hip crease.",
                "Plant your feet flat so your shins are vertical when your hips reach the top.",
                "Drive through your heels to extend your hips fully until torso and thighs form a flat tabletop.",
                "Squeeze your glutes hard for 1 second at lockout, then lower hips smoothly with control."
            ),
            tips = listOf(
                "Keep your chin tucked slightly toward your chest to prevent lower-back hyperextension.",
                "Use a barbell pad or folded mat for comfort across the hips."
            )
        ),
        Exercise(
            id = "banded_monster_walks",
            name = "Banded Monster Walks",
            muscleGroup = MuscleGroup.LEGS,
            secondaryMuscles = listOf("Gluteus Medius", "Hip Abductors", "Quads"),
            equipment = "Resistance Band",
            requiredEquipment = setOf(Equipment.RESISTANCE_BANDS),
            runnerFriendly = true,
            usesWeight = false,
            defaultSets = 3,
            defaultReps = 16,
            imageRes = R.drawable.ex_monster_walks,
            summary = "Dynamic lateral band walk activating outer glutes to stabilize knees during running.",
            instructions = listOf(
                "Loop a mini resistance band just above your knees or around your ankles and sink into an athletic quarter-squat.",
                "Keep your feet hip-width apart with toes pointing straight ahead and constant tension on the band.",
                "Take controlled sideways steps while keeping hips level and knees pushed outward.",
                "Complete half the reps moving left, then immediately reverse direction moving right."
            ),
            tips = listOf(
                "Never let your trailing foot snap all the way in—keep tension in the band the entire set.",
                "Avoid swaying your upper torso side to side as you step."
            )
        ),
        Exercise(
            id = "seated_db_shoulder_press",
            name = "Seated Dumbbell Shoulder Press",
            muscleGroup = MuscleGroup.SHOULDERS,
            secondaryMuscles = listOf("Triceps", "Upper Chest"),
            equipment = "Dumbbells & Adjustable Bench",
            requiredEquipment = setOf(Equipment.DUMBBELLS, Equipment.ADJUSTABLE_BENCH),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 10,
            defaultWeightKg = 14.0,
            imageRes = R.drawable.ex_seated_db_press,
            summary = "Supported overhead dumbbell press for balanced shoulder hypertrophy and control.",
            instructions = listOf(
                "Set an adjustable bench to a high upright angle (~80 degrees) and sit with back firmly supported.",
                "Start with dumbbells at ear level, palms facing forward and elbows slightly in front of your torso.",
                "Press both dumbbells smoothly overhead until arms extend cleanly without slamming weights together.",
                "Lower slowly back to ear height while keeping your ribs down and core engaged."
            ),
            tips = listOf(
                "Pressing slightly forward (~15 degrees in front of the shoulders) is gentler on the shoulder capsule.",
                "Keep your feet planted solidly on the floor throughout every rep."
            )
        ),
        Exercise(
            id = "cable_face_pulls",
            name = "Cable Face Pulls",
            muscleGroup = MuscleGroup.SHOULDERS,
            secondaryMuscles = listOf("Rear Deltoids", "Mid-Traps", "Rotator Cuff"),
            equipment = "Cable Machine & Rope",
            requiredEquipment = setOf(Equipment.CABLE_MACHINE),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 15,
            defaultWeightKg = 20.0,
            imageRes = R.drawable.ex_face_pulls,
            summary = "Essential rear-delt and rotator-cuff exercise for healthy shoulders and strong posture.",
            instructions = listOf(
                "Set a cable pulley with a rope attachment to upper-chest or forehead height.",
                "Grasp both ends of the rope with thumbs pointing back toward you and step back into tension.",
                "Pull the rope straight toward your forehead while splitting the handles apart and externally rotating your wrists.",
                "Pause briefly with elbows high and hands beside your ears, then extend arms slowly forward."
            ),
            tips = listOf(
                "Lead with your knuckles and thumbs rather than pulling your elbows behind your torso.",
                "Use light-to-moderate weight and focus on crisp rear-shoulder contraction."
            )
        ),
        Exercise(
            id = "hammer_curls",
            name = "Dumbbell Hammer Curls",
            muscleGroup = MuscleGroup.ARMS,
            secondaryMuscles = listOf("Brachialis", "Forearms", "Biceps"),
            equipment = "Dumbbells",
            requiredEquipment = setOf(Equipment.DUMBBELLS),
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 12.0,
            imageRes = R.drawable.ex_hammer_curls,
            summary = "Neutral-grip dumbbell curl strengthening the outer biceps, brachialis, and grip.",
            instructions = listOf(
                "Stand upright holding dumbbells at your sides with palms facing inward toward your thighs.",
                "Keep your elbows pinned close to your ribs and curl the weights upward with thumbs leading.",
                "Squeeze strongly at the top without rotating your wrists.",
                "Lower smoothly back down to full arm extension under control."
            ),
            tips = listOf(
                "Avoid leaning back or swinging your shoulders to start the curl.",
                "Great wrist-friendly alternative or complement to standard bicep curls."
            )
        ),
        Exercise(
            id = "russian_twists",
            name = "Russian Twists",
            muscleGroup = MuscleGroup.CORE,
            secondaryMuscles = listOf("Obliques", "Transverse Abs", "Hip Flexors"),
            equipment = "Bodyweight / Optional Weight",
            requiredEquipment = setOf(Equipment.BODYWEIGHT),
            runnerFriendly = true,
            usesWeight = true,
            defaultSets = 3,
            defaultReps = 20,
            defaultWeightKg = 5.0,
            imageRes = R.drawable.ex_russian_twists,
            summary = "Rotational core movement building oblique strength and torso control for athletic agility.",
            instructions = listOf(
                "Sit on a mat with knees bent and lean your straight torso back to about 45 degrees.",
                "Hold a light weight plate, dumbbell, or clasp your hands together in front of your chest.",
                "Rotate your ribcage smoothly to one side, tapping the weight lightly beside your hip.",
                "Brace your abs and twist across to the opposite side; keep heels hovering or lightly resting on the mat."
            ),
            tips = listOf(
                "Rotate your entire ribcage and shoulders rather than only waving your hands side to side.",
                "Set weight to 0 for pure bodyweight, or hold a dumbbell/kettlebell for added resistance."
            )
        )
    )

    private val byId: Map<String, Exercise> = all.associateBy { it.id }

    fun findById(id: String): Exercise? = byId[id]

    fun countExercisesUsing(equipment: Equipment): Int =
        all.count { equipment in it.requiredEquipment }

    fun proposeExercises(
        ownedEquipment: Set<Equipment>,
        onlyMyEquipment: Boolean,
        category: SessionCategory,
        excludeExerciseIds: Set<String> = emptySet(),
        limit: Int = 6
    ): List<Exercise> {
        val pool = all.filter { ex ->
            ex.id !in excludeExerciseIds && (!onlyMyEquipment || ex.isAccessibleWith(ownedEquipment))
        }
        val prioritized = when (category) {
            SessionCategory.RUNNERS -> pool.sortedByDescending {
                (if (it.runnerFriendly) 10 else 0) +
                    (if (it.muscleGroup == MuscleGroup.LEGS) 5 else 0) +
                    (if (it.muscleGroup == MuscleGroup.CORE) 4 else 0)
            }
            SessionCategory.UPPER_BODY -> pool.sortedByDescending {
                when (it.muscleGroup) {
                    MuscleGroup.CHEST, MuscleGroup.BACK -> 10
                    MuscleGroup.SHOULDERS, MuscleGroup.ARMS -> 8
                    else -> 1
                }
            }
            SessionCategory.LOWER_BODY -> pool.sortedByDescending {
                when (it.muscleGroup) {
                    MuscleGroup.LEGS -> 10
                    MuscleGroup.FULL_BODY -> 6
                    else -> 1
                }
            }
            SessionCategory.CORE -> pool.sortedByDescending {
                when (it.muscleGroup) {
                    MuscleGroup.CORE -> 10
                    MuscleGroup.FULL_BODY -> 5
                    else -> 1
                }
            }
            SessionCategory.MOBILITY -> pool.sortedByDescending {
                (if (!it.usesWeight) 8 else 0) +
                    (if (it.runnerFriendly) 5 else 0) +
                    (if (it.muscleGroup == MuscleGroup.CORE || it.muscleGroup == MuscleGroup.LEGS) 3 else 0)
            }
            SessionCategory.CONDITIONING -> pool.sortedByDescending {
                (if (it.muscleGroup == MuscleGroup.FULL_BODY) 8 else 0) +
                    (if (it.runnerFriendly) 5 else 0) +
                    (if (it.isTimedByDefault) 4 else 0)
            }
            SessionCategory.FULL_BODY, SessionCategory.CUSTOM -> pool.sortedByDescending {
                (if (it.usesWeight) 6 else 2) +
                    (if (it.isAccessibleWith(ownedEquipment)) 4 else 0)
            }
        }
        return prioritized.take(limit)
    }

    private fun cfg(
        id: String,
        exId: String,
        sets: Int = 3,
        reps: Int = 10,
        timedSec: Int? = null,
        weight: Double? = null,
        setRest: Int = 60,
        pauseAfter: Int = 90
    ) = SessionExerciseConfig(
        id = id,
        exerciseId = exId,
        sets = sets,
        isTimed = timedSec != null,
        reps = reps,
        durationSeconds = timedSec ?: 45,
        targetWeight = weight,
        restBetweenSetsSeconds = setRest,
        pauseAfterExerciseSeconds = pauseAfter
    )

    fun defaultTemplates(): List<SessionTemplate> = listOf(
        // ==================== 1. RUNNERS (4 sessions) ====================
        SessionTemplate(
            id = "tpl-runner-strength",
            name = "Runner's Leg Strength & Power",
            description = "Unilateral strength for faster stride economy, hill power, and resilient knees.",
            category = SessionCategory.RUNNERS,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("rs-1", "bulgarian_split_squat", sets = 3, reps = 10, weight = 14.0, setRest = 60, pauseAfter = 90),
                cfg("rs-2", "single_leg_rdl", sets = 3, reps = 10, weight = 12.0, setRest = 60, pauseAfter = 90),
                cfg("rs-3", "box_step_ups", sets = 3, reps = 12, weight = 10.0, setRest = 60, pauseAfter = 75),
                cfg("rs-4", "single_leg_calf_raises", sets = 3, reps = 15, weight = 8.0, setRest = 45, pauseAfter = 60),
                cfg("rs-5", "side_plank", sets = 3, timedSec = 35, setRest = 30, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-runner-injury-prev",
            name = "Runner's Hip Stability & Prehab",
            description = "Targets glute medius, hamstrings, and calves to prevent runner's knee and IT-band strain.",
            category = SessionCategory.RUNNERS,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("rip-1", "banded_clamshells", sets = 3, reps = 15, setRest = 30, pauseAfter = 60),
                cfg("rip-2", "glute_bridge", sets = 3, reps = 15, setRest = 45, pauseAfter = 60),
                cfg("rip-3", "single_leg_calf_raises", sets = 3, reps = 15, weight = 0.0, setRest = 45, pauseAfter = 60),
                cfg("rip-4", "dumbbell_lunges", sets = 3, reps = 12, weight = 12.0, setRest = 60, pauseAfter = 60),
                cfg("rip-5", "dead_bug", sets = 3, reps = 12, setRest = 30, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-runner-core",
            name = "Runner's Core & Stride Endurance",
            description = "Anti-rotation core control and posterior-chain stamina for late-race posture.",
            category = SessionCategory.RUNNERS,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("rc-1", "forearm_plank", sets = 3, timedSec = 45, setRest = 30, pauseAfter = 60),
                cfg("rc-2", "side_plank", sets = 3, timedSec = 35, setRest = 30, pauseAfter = 60),
                cfg("rc-3", "dead_bug", sets = 3, reps = 14, setRest = 30, pauseAfter = 60),
                cfg("rc-4", "kettlebell_swings", sets = 3, reps = 15, weight = 16.0, setRest = 60, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-runner-hill-sprint",
            name = "Hill & Sprint Power Builder",
            description = "Heavy compound leg drive and explosive hip snap for faster climbs and sprint kicks.",
            category = SessionCategory.RUNNERS,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("rhs-1", "barbell_back_squat", sets = 4, reps = 6, weight = 75.0, setRest = 90, pauseAfter = 120),
                cfg("rhs-2", "box_step_ups", sets = 3, reps = 10, weight = 12.0, setRest = 60, pauseAfter = 90),
                cfg("rhs-3", "kettlebell_swings", sets = 4, reps = 15, weight = 16.0, setRest = 60, pauseAfter = 75),
                cfg("rhs-4", "single_leg_calf_raises", sets = 3, reps = 15, weight = 10.0, setRest = 45, pauseAfter = 60),
                cfg("rhs-5", "hanging_leg_raises", sets = 3, reps = 10, setRest = 45, pauseAfter = 0)
            )
        ),

        // ==================== 2. UPPER BODY (3 sessions) ====================
        SessionTemplate(
            id = "tpl-upper-push",
            name = "Upper Body Push",
            description = "Chest, shoulders, and triceps hypertrophy focus with flat & incline presses.",
            category = SessionCategory.UPPER_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("up-1", "barbell_bench_press", sets = 4, reps = 8, weight = 65.0, setRest = 90, pauseAfter = 120),
                cfg("up-2", "incline_dumbbell_press", sets = 3, reps = 10, weight = 22.5, setRest = 60, pauseAfter = 90),
                cfg("up-3", "overhead_press", sets = 3, reps = 8, weight = 40.0, setRest = 75, pauseAfter = 90),
                cfg("up-4", "lateral_raises", sets = 3, reps = 12, weight = 8.0, setRest = 45, pauseAfter = 60),
                cfg("up-5", "tricep_pushdown", sets = 3, reps = 12, weight = 25.0, setRest = 45, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-upper-pull",
            name = "Upper Body Pull & Back",
            description = "Vertical and horizontal pulls for lats, upper back thickness, and biceps.",
            category = SessionCategory.UPPER_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("upl-1", "pull_ups", sets = 3, reps = 8, setRest = 75, pauseAfter = 90),
                cfg("upl-2", "barbell_row", sets = 4, reps = 8, weight = 55.0, setRest = 75, pauseAfter = 90),
                cfg("upl-3", "lat_pulldown", sets = 3, reps = 10, weight = 50.0, setRest = 60, pauseAfter = 75),
                cfg("upl-4", "bicep_curls", sets = 3, reps = 12, weight = 12.0, setRest = 45, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-arms-shoulders",
            name = "Shoulders & Arms Sculpt",
            description = "Focused deltoid, bicep, and tricep session with controlled short pauses.",
            category = SessionCategory.UPPER_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("as-1", "overhead_press", sets = 4, reps = 8, weight = 37.5, setRest = 75, pauseAfter = 90),
                cfg("as-2", "lateral_raises", sets = 4, reps = 12, weight = 8.0, setRest = 45, pauseAfter = 60),
                cfg("as-3", "bicep_curls", sets = 3, reps = 12, weight = 12.5, setRest = 45, pauseAfter = 60),
                cfg("as-4", "tricep_pushdown", sets = 3, reps = 12, weight = 25.0, setRest = 45, pauseAfter = 60),
                cfg("as-5", "push_ups", sets = 2, reps = 15, setRest = 45, pauseAfter = 0)
            )
        ),

        // ==================== 3. LOWER BODY (2 sessions) ====================
        SessionTemplate(
            id = "tpl-lower-power",
            name = "Lower Body Strength & Power",
            description = "Heavy barbell squats and posterior-chain work for maximum leg strength.",
            category = SessionCategory.LOWER_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("lp-1", "barbell_back_squat", sets = 4, reps = 6, weight = 85.0, setRest = 90, pauseAfter = 120),
                cfg("lp-2", "romanian_deadlift", sets = 3, reps = 10, weight = 60.0, setRest = 75, pauseAfter = 90),
                cfg("lp-3", "dumbbell_lunges", sets = 3, reps = 12, weight = 15.0, setRest = 60, pauseAfter = 90),
                cfg("lp-4", "single_leg_calf_raises", sets = 3, reps = 15, weight = 10.0, setRest = 45, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-glutes-posterior",
            name = "Glutes & Posterior Chain",
            description = "Hamstring and glute builder combining bilateral hinges and single-leg stability.",
            category = SessionCategory.LOWER_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("gp-1", "romanian_deadlift", sets = 4, reps = 8, weight = 60.0, setRest = 75, pauseAfter = 90),
                cfg("gp-2", "bulgarian_split_squat", sets = 3, reps = 10, weight = 14.0, setRest = 60, pauseAfter = 90),
                cfg("gp-3", "single_leg_rdl", sets = 3, reps = 10, weight = 12.0, setRest = 60, pauseAfter = 75),
                cfg("gp-4", "glute_bridge", sets = 3, reps = 15, setRest = 45, pauseAfter = 60),
                cfg("gp-5", "banded_clamshells", sets = 3, reps = 15, setRest = 30, pauseAfter = 0)
            )
        ),

        // ==================== 4. FULL BODY (3 sessions) ====================
        SessionTemplate(
            id = "tpl-full-body",
            name = "Full Body Foundations",
            description = "Classic compound strength session hitting legs, push, pull, and core.",
            category = SessionCategory.FULL_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("fb-1", "barbell_back_squat", sets = 3, reps = 8, weight = 70.0, setRest = 75, pauseAfter = 120),
                cfg("fb-2", "barbell_bench_press", sets = 3, reps = 8, weight = 60.0, setRest = 75, pauseAfter = 120),
                cfg("fb-3", "barbell_row", sets = 3, reps = 10, weight = 50.0, setRest = 60, pauseAfter = 90),
                cfg("fb-4", "overhead_press", sets = 3, reps = 8, weight = 35.0, setRest = 60, pauseAfter = 90),
                cfg("fb-5", "forearm_plank", sets = 3, timedSec = 45, setRest = 45, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-dumbbell-full-body",
            name = "Dumbbell Home Full Body",
            description = "Total-body strength routine built around dumbbells and an adjustable bench.",
            category = SessionCategory.FULL_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("dfb-1", "incline_dumbbell_press", sets = 3, reps = 10, weight = 20.0, setRest = 60, pauseAfter = 90),
                cfg("dfb-2", "dumbbell_lunges", sets = 3, reps = 12, weight = 14.0, setRest = 60, pauseAfter = 90),
                cfg("dfb-3", "single_leg_rdl", sets = 3, reps = 10, weight = 12.0, setRest = 60, pauseAfter = 75),
                cfg("dfb-4", "lateral_raises", sets = 3, reps = 12, weight = 8.0, setRest = 45, pauseAfter = 60),
                cfg("dfb-5", "bicep_curls", sets = 3, reps = 12, weight = 12.0, setRest = 45, pauseAfter = 60),
                cfg("dfb-6", "forearm_plank", sets = 3, timedSec = 45, setRest = 45, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-athletic-total",
            name = "Athletic Strength & Balance",
            description = "Blends unilateral leg strength, pull-ups, and explosive kettlebell work.",
            category = SessionCategory.FULL_BODY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("at-1", "bulgarian_split_squat", sets = 3, reps = 10, weight = 14.0, setRest = 60, pauseAfter = 90),
                cfg("at-2", "pull_ups", sets = 3, reps = 8, setRest = 60, pauseAfter = 90),
                cfg("at-3", "push_ups", sets = 3, reps = 15, setRest = 45, pauseAfter = 75),
                cfg("at-4", "kettlebell_swings", sets = 3, reps = 15, weight = 16.0, setRest = 60, pauseAfter = 60),
                cfg("at-5", "side_plank", sets = 3, timedSec = 35, setRest = 30, pauseAfter = 0)
            )
        ),

        // ==================== 5. CORE & ABS (2 sessions) ====================
        SessionTemplate(
            id = "tpl-core-stability",
            name = "Deep Core Stability",
            description = "Isometric and anti-extension trunk workout with zero gym machines needed.",
            category = SessionCategory.CORE,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("cs-1", "forearm_plank", sets = 3, timedSec = 50, setRest = 30, pauseAfter = 60),
                cfg("cs-2", "side_plank", sets = 3, timedSec = 40, setRest = 30, pauseAfter = 60),
                cfg("cs-3", "dead_bug", sets = 3, reps = 14, setRest = 30, pauseAfter = 60),
                cfg("cs-4", "glute_bridge", sets = 3, reps = 15, setRest = 30, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-core-advanced",
            name = "Bar & Kettlebell Core Blaster",
            description = "High-intensity hanging abs, lateral holds, and explosive posterior bracing.",
            category = SessionCategory.CORE,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("ca-1", "hanging_leg_raises", sets = 4, reps = 12, setRest = 45, pauseAfter = 60),
                cfg("ca-2", "forearm_plank", sets = 3, timedSec = 60, setRest = 30, pauseAfter = 60),
                cfg("ca-3", "side_plank", sets = 3, timedSec = 40, setRest = 30, pauseAfter = 60),
                cfg("ca-4", "kettlebell_swings", sets = 3, reps = 18, weight = 16.0, setRest = 45, pauseAfter = 0)
            )
        ),

        // ==================== 6. CONDITIONING & HIIT (2 sessions) ====================
        SessionTemplate(
            id = "tpl-kb-hiit",
            name = "Kettlebell & Box HIIT Circuit",
            description = "Fast-paced metabolic conditioning with short rests to push heart rate & work capacity.",
            category = SessionCategory.CONDITIONING,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("kh-1", "kettlebell_swings", sets = 4, reps = 18, weight = 16.0, setRest = 30, pauseAfter = 45),
                cfg("kh-2", "box_step_ups", sets = 3, reps = 14, weight = 8.0, setRest = 30, pauseAfter = 45),
                cfg("kh-3", "push_ups", sets = 3, reps = 15, setRest = 30, pauseAfter = 45),
                cfg("kh-4", "forearm_plank", sets = 3, timedSec = 40, setRest = 30, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-runner-home-bw",
            name = "Zero-Gear Home Bodyweight Circuit",
            description = "100% bodyweight strength & endurance session you can do anywhere with zero equipment.",
            category = SessionCategory.CONDITIONING,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("rh-1", "glute_bridge", sets = 3, reps = 15, setRest = 30, pauseAfter = 45),
                cfg("rh-2", "single_leg_calf_raises", sets = 3, reps = 15, weight = 0.0, setRest = 30, pauseAfter = 45),
                cfg("rh-3", "push_ups", sets = 3, reps = 12, setRest = 45, pauseAfter = 45),
                cfg("rh-4", "forearm_plank", sets = 3, timedSec = 45, setRest = 30, pauseAfter = 45),
                cfg("rh-5", "side_plank", sets = 2, timedSec = 35, setRest = 30, pauseAfter = 45),
                cfg("rh-6", "dead_bug", sets = 3, reps = 12, setRest = 30, pauseAfter = 0)
            )
        ),

        // ==================== 7. RECOVERY & PREHAB (2 sessions) ====================
        SessionTemplate(
            id = "tpl-post-run-reset",
            name = "Post-Run Glute & Hip Reset",
            description = "Low-impact activation and tendon care ideal after an easy run or on recovery days.",
            category = SessionCategory.MOBILITY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("prr-1", "glute_bridge", sets = 2, reps = 15, setRest = 30, pauseAfter = 45),
                cfg("prr-2", "banded_clamshells", sets = 2, reps = 15, setRest = 30, pauseAfter = 45),
                cfg("prr-3", "dead_bug", sets = 2, reps = 10, setRest = 30, pauseAfter = 45),
                cfg("prr-4", "single_leg_calf_raises", sets = 2, reps = 12, weight = 0.0, setRest = 30, pauseAfter = 0)
            )
        ),
        SessionTemplate(
            id = "tpl-morning-activation",
            name = "10-Min Morning Activation",
            description = "Quick bodyweight wake-up routine for core, glutes, and posture before work or a run.",
            category = SessionCategory.MOBILITY,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                cfg("ma-1", "glute_bridge", sets = 2, reps = 12, setRest = 20, pauseAfter = 30),
                cfg("ma-2", "dead_bug", sets = 2, reps = 10, setRest = 20, pauseAfter = 30),
                cfg("ma-3", "push_ups", sets = 2, reps = 10, setRest = 30, pauseAfter = 30),
                cfg("ma-4", "forearm_plank", sets = 2, timedSec = 30, setRest = 20, pauseAfter = 0)
            )
        )
    )
}

package com.odyssey.fitnessapp.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlin.time.Instant

// Mirrors of the backend contract (see specificatii-app-fitness.md, section 7, "Contract sync").

/** ISO-8601 on the wire, in both directions (the server sends offsets, e.g. "...Z"). */
object IsoInstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("IsoInstant", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}

typealias IsoInstant = @Serializable(with = IsoInstantSerializer::class) Instant

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

@Serializable
data class CredentialsDto(val email: String, val password: String)

@Serializable
data class AuthResponseDto(val token: String, val refreshToken: String? = null, val expiresInSeconds: Long? = null)

@Serializable
data class RefreshRequestDto(val refreshToken: String)

@Serializable
data class UserDto(val id: String, val email: String, val weightUnit: String)

@Serializable
data class UpdateUserDto(val weightUnit: String)

@Serializable
data class ErrorResponseDto(val message: String? = null, val fieldErrors: Map<String, String>? = null)

@Serializable
data class MuscleGroupDto(val id: String, val name: String)

@Serializable
data class SyncExerciseDto(
    val id: String,
    val name: String,
    val muscleGroupId: String,
    val custom: Boolean,
    val modifiedAt: IsoInstant,
    /** How-to content of a library exercise, only in a pull; null for custom exercises. */
    val content: ExerciseContentDto? = null,
)

/** Keys are English identifiers (translated in the UI); media paths are relative to /api/exercise-media/. */
@Serializable
data class ExerciseContentDto(
    val equipment: String? = null,
    val level: String? = null,
    val category: String? = null,
    val mechanic: String? = null,
    val force: String? = null,
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val instructions: List<String> = emptyList(),
    val mediaFrames: List<String> = emptyList(),
    val mediaThumbnail: String? = null,
)

@Serializable
data class SyncRoutineExerciseDto(
    val id: String,
    val exerciseId: String,
    val orderIndex: Int,
    val targetSets: Int,
    val targetReps: Int,
    /** Null = automatic rest (sized per set on the phone). */
    val restSeconds: Int?,
    val supersetGroup: Int? = null,
    /** Bottom of the rep range (top = targetReps); null = single target. */
    val targetRepsMin: Int? = null,
)

@Serializable
data class SyncRoutineDto(
    val id: String,
    val name: String,
    val modifiedAt: IsoInstant,
    val exercises: List<SyncRoutineExerciseDto>,
)

/** Always kg on the wire; conversion to the user's unit is a display concern. */
@Serializable
data class SyncSetDto(
    val id: String,
    val exerciseId: String,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val warmup: Boolean,
    /** Reps in reserve, 0-6 (6 = six or more); null = not given. */
    val rir: Int? = null,
)

@Serializable
data class SyncSessionDto(
    val id: String,
    val routineId: String? = null,
    val startedAt: IsoInstant,
    val endedAt: IsoInstant? = null,
    val modifiedAt: IsoInstant,
    val sets: List<SyncSetDto>,
)

/** The account's onboarding answers; [id] is the account's. Choices are enum names, dates ISO. */
@Serializable
data class SyncTrainingProfileDto(
    val id: String,
    val focus: String? = null,
    val experience: String? = null,
    val daysPerWeek: Int? = null,
    val sessionMinutes: Int? = null,
    val gymType: String? = null,
    val equipment: List<String> = emptyList(),
    val priorityMuscles: List<String> = emptyList(),
    val guided: Boolean? = null,
    val sex: String? = null,
    val birthDate: String? = null,
    val heightCm: Double? = null,
    val modifiedAt: IsoInstant,
)

/** A training plan: its routines in order; the active one is the one with the latest [activatedAt]. */
@Serializable
data class SyncSplitDto(
    val id: String,
    val name: String,
    val templateKey: String? = null,
    val routineIds: List<String>,
    val activatedAt: IsoInstant? = null,
    val modifiedAt: IsoInstant,
)

@Serializable
data class SyncDeletionDto(val entityType: String, val id: String, val deletedAt: IsoInstant)

/** A custom food; nutrients per 100 g, 2 decimals. */
@Serializable
data class SyncFoodDto(
    val id: String,
    val name: String,
    val brand: String? = null,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
    val modifiedAt: IsoInstant,
)

/** A logged food: name and nutrients are the copy taken when it was logged. Days are ISO dates. */
@Serializable
data class SyncFoodEntryDto(
    val id: String,
    val loggedOn: String,
    val meal: String,
    val foodId: String? = null,
    val foodName: String,
    val foodBrand: String? = null,
    val quantityGrams: Double,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val modifiedAt: IsoInstant,
)

/** Always kg on the wire, like workout weights. */
@Serializable
data class SyncBodyWeightDto(val id: String, val measuredOn: String, val weightKg: Double, val modifiedAt: IsoInstant)

@Serializable
data class NutritionGoalDto(val effectiveFrom: String, val kcal: Int, val proteinG: Int, val carbsG: Int, val fatG: Int)

/** Pushed: only custom types. Pulled: predefined ones too, with an English key as [name]. */
@Serializable
data class SyncMeasurementTypeDto(
    val id: String,
    val name: String,
    val unit: String,
    val custom: Boolean,
    val modifiedAt: IsoInstant,
)

/** [value] is cm (lengths) or % (body fat), 4 decimals. */
@Serializable
data class SyncMeasurementDto(
    val id: String,
    val typeId: String,
    val measuredOn: String,
    val value: Double,
    val modifiedAt: IsoInstant,
)

/** Metadata only; the JPEG goes through /api/photos/{id}/content. [hasContent] is set by the server. */
@Serializable
data class SyncPhotoDto(
    val id: String,
    val takenOn: String,
    val pose: String,
    val modifiedAt: IsoInstant,
    val hasContent: Boolean = false,
)

@Serializable
data class SyncPushRequestDto(
    val exercises: List<SyncExerciseDto> = emptyList(),
    val routines: List<SyncRoutineDto> = emptyList(),
    val sessions: List<SyncSessionDto> = emptyList(),
    val foods: List<SyncFoodDto> = emptyList(),
    val foodEntries: List<SyncFoodEntryDto> = emptyList(),
    val bodyWeights: List<SyncBodyWeightDto> = emptyList(),
    val measurementTypes: List<SyncMeasurementTypeDto> = emptyList(),
    val measurements: List<SyncMeasurementDto> = emptyList(),
    val photos: List<SyncPhotoDto> = emptyList(),
    val deletions: List<SyncDeletionDto> = emptyList(),
    val trainingProfiles: List<SyncTrainingProfileDto> = emptyList(),
    val splits: List<SyncSplitDto> = emptyList(),
)

@Serializable
data class SyncItemResultDto(
    val entityType: String? = null,
    val id: String? = null,
    val status: String,
    val message: String? = null,
)

@Serializable
data class SyncPushResponseDto(val results: List<SyncItemResultDto>)

@Serializable
data class SyncPersonalRecordDto(
    val exerciseId: String,
    val recordType: String,
    val valueKg: Double,
    val achievedAt: IsoInstant,
    val workoutSetId: String,
)

@Serializable
data class SyncPullResponseDto(
    val cursor: IsoInstant,
    val user: UserDto,
    val muscleGroups: List<MuscleGroupDto>,
    val exercises: List<SyncExerciseDto>,
    val routines: List<SyncRoutineDto>,
    val sessions: List<SyncSessionDto>,
    val personalRecords: List<SyncPersonalRecordDto>,
    val foods: List<SyncFoodDto> = emptyList(),
    val foodEntries: List<SyncFoodEntryDto> = emptyList(),
    val bodyWeights: List<SyncBodyWeightDto> = emptyList(),
    val nutritionGoals: List<NutritionGoalDto> = emptyList(),
    val measurementTypes: List<SyncMeasurementTypeDto> = emptyList(),
    val measurements: List<SyncMeasurementDto> = emptyList(),
    val photos: List<SyncPhotoDto> = emptyList(),
    val deletions: List<SyncDeletionDto>,
    /** Null: never answered (or a server from before it existed). */
    val trainingProfile: SyncTrainingProfileDto? = null,
    val splits: List<SyncSplitDto> = emptyList(),
)

/** A food offered by the server's search (an Open Food Facts product or a custom food). */
@Serializable
data class FoodDto(
    val id: String,
    val source: String,
    val barcode: String? = null,
    val name: String,
    val brand: String? = null,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
)

/** [complete] is false when Open Food Facts could not be asked (results come from the server's cache). */
@Serializable
data class FoodSearchResponseDto(val complete: Boolean, val results: List<FoodDto>)

/**
 * A barcode lookup: [status] "found" ([food] set), "incomplete" (the product exists without the values
 * needed to log it; [name]/[brand] when known) or "not_found".
 */
@Serializable
data class BarcodeLookupDto(
    val status: String,
    val food: FoodDto? = null,
    val name: String? = null,
    val brand: String? = null,
)

/** AI meal scan availability; the allowance resets at [resetsAt] (UTC midnight). */
@Serializable
data class MealScanStatusDto(val enabled: Boolean, val dailyLimit: Int, val remainingToday: Int, val resetsAt: String)

/** Estimates only, already within the food log's limits; nothing is logged by the server. */
@Serializable
data class MealScanResponseDto(val foods: List<ScannedFoodDto>, val note: String? = null, val remainingToday: Int)

@Serializable
data class ScannedFoodDto(
    val name: String,
    val grams: Double,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
)

/** The daily-targets questionnaire; kg and cm. Null = not answered (the server or its AI coach decides). */
@Serializable
data class GoalQuestionnaireDto(
    val sex: com.odyssey.fitnessapp.domain.Sex,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val bodyFatPercent: Double? = null,
    val occupation: com.odyssey.fitnessapp.domain.Occupation,
    val trainingSessionsPerWeek: Int,
    val trainingMinutes: Int,
    val goal: com.odyssey.fitnessapp.domain.BodyGoal? = null,
    val pace: com.odyssey.fitnessapp.domain.Pace? = null,
    val targetWeightKg: Double? = null,
    val carbPreference: com.odyssey.fitnessapp.domain.CarbPreference? = null,
    val description: String? = null,
)

/** [mcpUrl]: what the user adds in the AI app; null when the server has the connector off. */
@Serializable
data class ConnectionsDto(val mcpUrl: String? = null, val connections: List<ConnectionDto> = emptyList())

@Serializable
data class ConnectionDto(
    val id: String,
    val app: String,
    val scopes: List<String>,
    val connectedAt: String,
    val lastUsedAt: String? = null,
)

@Serializable
data class GoalPlanStatusDto(val coachEnabled: Boolean, val dailyLimit: Int, val remainingToday: Int)

/** A proposal; nothing is saved on the server until the targets are set with PUT /api/nutrition/goals. */
@Serializable
data class GoalPlanDto(
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val restingKcal: Int,
    val maintenanceKcal: Int,
    val exerciseKcal: Int,
    val adjustmentKcal: Int,
    val formula: String,
    val weeklyChangeKg: Double,
    val weeksToTarget: Int? = null,
    val targetWeightKg: Double? = null,
    val proteinPerKg: Double,
    val limitedByFloor: Boolean,
    val goal: com.odyssey.fitnessapp.domain.BodyGoal,
    val pace: com.odyssey.fitnessapp.domain.Pace,
    val carbPreference: com.odyssey.fitnessapp.domain.CarbPreference,
    val coach: GoalCoachDto? = null,
    /** NOT_ASKED, USED, UNAVAILABLE, LIMIT_REACHED */
    val coachStatus: String,
    val coachRemainingToday: Int,
)

@Serializable
data class GoalCoachDto(val summary: String, val tips: List<String> = emptyList(), val warning: String? = null)

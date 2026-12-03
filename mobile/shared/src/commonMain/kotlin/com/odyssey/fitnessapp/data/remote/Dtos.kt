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
data class AuthResponseDto(val token: String)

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
)

@Serializable
data class SyncRoutineExerciseDto(
    val id: String,
    val exerciseId: String,
    val orderIndex: Int,
    val targetSets: Int,
    val targetReps: Int,
    val restSeconds: Int,
    val supersetGroup: Int? = null,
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

@Serializable
data class SyncDeletionDto(val entityType: String, val id: String, val deletedAt: IsoInstant)

@Serializable
data class SyncPushRequestDto(
    val exercises: List<SyncExerciseDto> = emptyList(),
    val routines: List<SyncRoutineDto> = emptyList(),
    val sessions: List<SyncSessionDto> = emptyList(),
    val deletions: List<SyncDeletionDto> = emptyList(),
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
    val deletions: List<SyncDeletionDto>,
)

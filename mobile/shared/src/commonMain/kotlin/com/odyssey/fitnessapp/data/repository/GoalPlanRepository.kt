package com.odyssey.fitnessapp.data.repository

import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.GoalPlanDto
import com.odyssey.fitnessapp.data.remote.GoalQuestionnaireDto
import com.odyssey.fitnessapp.domain.GoalAnswers
import com.odyssey.fitnessapp.domain.GoalQuestionnaireRules
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

data class GoalCoachAvailability(val enabled: Boolean, val dailyLimit: Int, val remainingToday: Int)

sealed interface GoalPlanOutcome {
    data class Planned(val plan: GoalPlanDto) : GoalPlanOutcome
    data object Offline : GoalPlanOutcome
    data object Failed : GoalPlanOutcome
}

/**
 * The daily-targets questionnaire: online, like setting the targets. The answers are sent for one
 * calculation (the server keeps nothing) and saved only on this phone, with the account's data
 * (wiped at sign-out), to prefill the next questionnaire.
 */
class GoalPlanRepository(
    private val database: LocalDatabase,
    private val api: FitnessApi,
) {
    suspend fun savedAnswers(): GoalAnswers? = withContext(database.io) {
        database.db.localStateQueries.selectValue(ANSWERS_KEY).executeAsOneOrNull()?.let {
            try {
                ApiJson.decodeFromString(GoalAnswers.serializer(), it)
            } catch (e: SerializationException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
    }

    suspend fun saveAnswers(answers: GoalAnswers) = withContext(database.io) {
        database.db.localStateQueries.putValue(ANSWERS_KEY, ApiJson.encodeToString(GoalAnswers.serializer(), answers))
    }

    /** Null when the server can't be reached. @throws ApiException.Unauthorized when the session expired */
    suspend fun availability(): GoalCoachAvailability? = try {
        api.goalPlanStatus().let { GoalCoachAvailability(it.coachEnabled, it.dailyLimit, it.remainingToday) }
    } catch (e: ApiException.Unauthorized) {
        throw e
    } catch (e: ApiException) {
        null
    }

    /** @throws ApiException.Unauthorized when the session expired */
    suspend fun plan(answers: GoalAnswers): GoalPlanOutcome {
        val request = toRequest(answers) ?: return GoalPlanOutcome.Failed
        return try {
            GoalPlanOutcome.Planned(api.planGoals(request))
        } catch (e: ApiException.Unauthorized) {
            throw e
        } catch (e: ApiException.Network) {
            GoalPlanOutcome.Offline
        } catch (e: ApiException) {
            GoalPlanOutcome.Failed
        }
    }

    companion object {
        private const val ANSWERS_KEY = "nutrition.goal_answers"

        /** Null until every step is answered. */
        fun toRequest(a: GoalAnswers): GoalQuestionnaireDto? {
            if (!GoalQuestionnaireRules.complete(a)) return null
            val description = a.description.trim().takeIf { it.isNotEmpty() }
            return GoalQuestionnaireDto(
                sex = a.sex!!,
                age = a.age!!,
                heightCm = a.heightCm!!,
                weightKg = a.weightKg!!,
                bodyFatPercent = a.bodyFatPercent,
                occupation = a.occupation!!,
                trainingSessionsPerWeek = a.sessionsPerWeek!!,
                trainingMinutes = a.minutesPerSession!!,
                goal = if (a.decideForMe) null else a.goal,
                pace = if (a.decideForMe) null else a.pace,
                targetWeightKg = if (a.decideForMe) null else a.targetWeightKg,
                carbPreference = a.carbPreference,
                description = description,
            )
        }
    }
}

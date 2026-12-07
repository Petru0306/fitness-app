package com.odyssey.fitnessapp.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlin.time.Instant

/**
 * HTTP client for the backend. Every failure surfaces as an [ApiException]; coroutine
 * cancellation is never swallowed.
 *
 * @param engine null selects the platform engine (OkHttp on Android, Darwin on iOS); tests pass a mock.
 */
class FitnessApi(
    baseUrl: String,
    private val tokenProvider: suspend () -> String?,
    engine: HttpClientEngine? = null,
) {
    private val baseUrl = baseUrl.trimEnd('/')

    private val client: HttpClient = run {
        val config: HttpClientConfig<*>.() -> Unit = {
            expectSuccess = false
            install(ContentNegotiation) { json(ApiJson) }
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 60_000
            }
        }
        if (engine == null) HttpClient(config) else HttpClient(engine, config)
    }

    suspend fun register(email: String, password: String): String = call {
        val response = client.post("$baseUrl/api/auth/register") { json(CredentialsDto(email, password)) }
        when (response.status) {
            HttpStatusCode.Created, HttpStatusCode.OK -> response.body<AuthResponseDto>().token
            HttpStatusCode.Conflict -> throw ApiException.EmailTaken()
            else -> throw failure(response)
        }
    }

    suspend fun login(email: String, password: String): String = call {
        val response = client.post("$baseUrl/api/auth/login") { json(CredentialsDto(email, password)) }
        when (response.status) {
            HttpStatusCode.OK -> response.body<AuthResponseDto>().token
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> throw ApiException.InvalidCredentials()
            else -> throw failure(response)
        }
    }

    /**
     * Takes the token explicitly rather than through [tokenProvider]: it is called while signing in,
     * before the new token is published, and the provider may wait on that very sign-in.
     */
    suspend fun currentUser(token: String): UserDto = call {
        client.get("$baseUrl/api/users/me") { bearerAuth(token) }.bodyOrThrow()
    }

    suspend fun updateWeightUnit(weightUnit: String): UserDto = call {
        client.patch("$baseUrl/api/users/me") {
            authorize()
            json(UpdateUserDto(weightUnit))
        }.bodyOrThrow()
    }

    suspend fun searchFoods(query: String): FoodSearchResponseDto = call {
        client.get("$baseUrl/api/foods/search") {
            authorize()
            parameter("q", query)
        }.bodyOrThrow()
    }

    /** Returns the whole goal history after the change. */
    suspend fun setNutritionGoal(goal: NutritionGoalDto): List<NutritionGoalDto> = call {
        client.put("$baseUrl/api/nutrition/goals") {
            authorize()
            json(goal)
        }.bodyOrThrow()
    }

    suspend fun push(request: SyncPushRequestDto): SyncPushResponseDto = call {
        client.post("$baseUrl/api/sync/push") {
            authorize()
            json(request)
        }.bodyOrThrow()
    }

    suspend fun pull(since: Instant?): SyncPullResponseDto = call {
        client.get("$baseUrl/api/sync/pull") {
            authorize()
            if (since != null) parameter("since", since.toString())
        }.bodyOrThrow()
    }

    /** Uploads a progress photo's JPEG; its metadata must already be on the server. Idempotent. */
    suspend fun uploadPhoto(id: String, jpeg: ByteArray): Unit = call {
        val response = client.put("$baseUrl/api/photos/$id/content") {
            authorize()
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }
        if (!response.status.isSuccess()) throw failure(response)
    }

    suspend fun downloadPhoto(id: String): ByteArray = call {
        client.get("$baseUrl/api/photos/$id/content") { authorize() }.bodyOrThrow()
    }

    suspend fun mealScanStatus(): MealScanStatusDto = call {
        client.get("$baseUrl/api/meals/scan") { authorize() }.bodyOrThrow()
    }

    /** Sends a meal photo for AI estimates. 429 = today's allowance is used up, 503 = scanning unavailable. */
    suspend fun scanMeal(jpeg: ByteArray): MealScanResponseDto = call {
        client.post("$baseUrl/api/meals/scan") {
            authorize()
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }.bodyOrThrow()
    }

    private suspend fun HttpRequestBuilder.authorize() {
        val token = tokenProvider() ?: throw ApiException.Unauthorized()
        bearerAuth(token)
    }

    private inline fun <reified T> HttpRequestBuilder.json(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend inline fun <reified T> HttpResponse.bodyOrThrow(): T =
        if (status.isSuccess()) body() else throw failure(this)

    private suspend fun failure(response: HttpResponse): ApiException = when (response.status) {
        // Spring Security answers 403 (not 401) to a request without valid credentials.
        HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> ApiException.Unauthorized()
        HttpStatusCode.BadRequest -> ApiException.Validation(
            runCatching { response.body<ErrorResponseDto>().fieldErrors }.getOrNull().orEmpty()
        )
        else -> ApiException.Server(response.status.value)
    }

    private inline fun <T> call(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        throw e
    } catch (e: Exception) {
        throw ApiException.Network(e)
    }
}

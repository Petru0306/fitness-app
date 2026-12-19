package com.odyssey.fitnessapp.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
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
    /**
     * Called with a token the server rejected; returns true when a new token is available to
     * retry with. Null: rejected requests fail with [ApiException.Unauthorized].
     */
    private val tokenRefresher: (suspend (rejected: String) -> Boolean)? = null,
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

    suspend fun register(email: String, password: String): AuthResponseDto = call {
        val response = client.post("$baseUrl/api/auth/register") { json(CredentialsDto(email, password)) }
        when (response.status) {
            HttpStatusCode.Created, HttpStatusCode.OK -> response.body<AuthResponseDto>()
            HttpStatusCode.Conflict -> throw ApiException.EmailTaken()
            HttpStatusCode.Forbidden -> throw ApiException.RegistrationClosed()
            else -> throw failure(response)
        }
    }

    suspend fun login(email: String, password: String): AuthResponseDto = call {
        val response = client.post("$baseUrl/api/auth/login") { json(CredentialsDto(email, password)) }
        when (response.status) {
            HttpStatusCode.OK -> response.body<AuthResponseDto>()
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> throw ApiException.InvalidCredentials()
            HttpStatusCode.TooManyRequests -> throw ApiException.TooManyAttempts(
                response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()?.takeIf { it > 0 }
            )
            else -> throw failure(response)
        }
    }

    /**
     * Exchanges a refresh token (used up by this call) for a new pair.
     * [ApiException.Unauthorized]: it's no longer valid, the user must sign in again.
     */
    suspend fun refresh(refreshToken: String): AuthResponseDto = call {
        client.post("$baseUrl/api/auth/refresh") { json(RefreshRequestDto(refreshToken)) }.bodyOrThrow()
    }

    /** Ends this device's session on the server. */
    suspend fun logout(refreshToken: String): Unit = call {
        val response = client.post("$baseUrl/api/auth/logout") { json(RefreshRequestDto(refreshToken)) }
        if (!response.status.isSuccess()) throw failure(response)
    }

    /**
     * Takes the token explicitly rather than through [tokenProvider]: it is called while signing in,
     * before the new token is published, and the provider may wait on that very sign-in.
     */
    suspend fun currentUser(token: String): UserDto = call {
        client.get("$baseUrl/api/users/me") { bearerAuth(token) }.bodyOrThrow()
    }

    suspend fun updateWeightUnit(weightUnit: String): UserDto = call {
        authorized { token ->
            client.patch("$baseUrl/api/users/me") {
                bearerAuth(token)
                json(UpdateUserDto(weightUnit))
            }
        }.bodyOrThrow()
    }

    suspend fun searchFoods(query: String): FoodSearchResponseDto = call {
        authorized { token ->
            client.get("$baseUrl/api/foods/search") {
                bearerAuth(token)
                parameter("q", query)
            }
        }.bodyOrThrow()
    }

    /** Returns the whole goal history after the change. */
    suspend fun setNutritionGoal(goal: NutritionGoalDto): List<NutritionGoalDto> = call {
        authorized { token ->
            client.put("$baseUrl/api/nutrition/goals") {
                bearerAuth(token)
                json(goal)
            }
        }.bodyOrThrow()
    }

    /** The AI apps connected to this account. */
    suspend fun connections(): ConnectionsDto = call {
        authorized { token -> client.get("$baseUrl/api/connections") { bearerAuth(token) } }.bodyOrThrow()
    }

    /** Ends an AI app's access at once. Already gone counts as done. */
    suspend fun disconnect(connectionId: String): Unit = call {
        val response = authorized { token -> client.delete("$baseUrl/api/connections/$connectionId") { bearerAuth(token) } }
        if (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) throw failure(response)
    }

    suspend fun goalPlanStatus(): GoalPlanStatusDto = call {
        authorized { token -> client.get("$baseUrl/api/nutrition/goals/plan") { bearerAuth(token) } }.bodyOrThrow()
    }

    /** Proposed daily targets for the questionnaire's answers; nothing is saved. */
    suspend fun planGoals(answers: GoalQuestionnaireDto): GoalPlanDto = call {
        authorized { token ->
            client.post("$baseUrl/api/nutrition/goals/plan") {
                bearerAuth(token)
                json(answers)
            }
        }.bodyOrThrow()
    }

    suspend fun push(request: SyncPushRequestDto): SyncPushResponseDto = call {
        authorized { token ->
            client.post("$baseUrl/api/sync/push") {
                bearerAuth(token)
                json(request)
            }
        }.bodyOrThrow()
    }

    suspend fun pull(since: Instant?): SyncPullResponseDto = call {
        authorized { token ->
            client.get("$baseUrl/api/sync/pull") {
                bearerAuth(token)
                if (since != null) parameter("since", since.toString())
            }
        }.bodyOrThrow()
    }

    /** Uploads a progress photo's JPEG; its metadata must already be on the server. Idempotent. */
    suspend fun uploadPhoto(id: String, jpeg: ByteArray): Unit = call {
        val response = authorized { token ->
            client.put("$baseUrl/api/photos/$id/content") {
                bearerAuth(token)
                contentType(ContentType.Image.JPEG)
                setBody(jpeg)
            }
        }
        if (!response.status.isSuccess()) throw failure(response)
    }

    suspend fun downloadPhoto(id: String): ByteArray = call {
        authorized { token -> client.get("$baseUrl/api/photos/$id/content") { bearerAuth(token) } }.bodyOrThrow()
    }

    suspend fun mealScanStatus(): MealScanStatusDto = call {
        authorized { token -> client.get("$baseUrl/api/meals/scan") { bearerAuth(token) } }.bodyOrThrow()
    }

    /**
     * Sends a meal photo, a description of the meal, or both, for AI estimates (one counts against
     * the daily allowance). 429 = today's allowance is used up, 503 = scanning unavailable.
     */
    suspend fun estimateMeal(jpeg: ByteArray?, description: String?): MealScanResponseDto {
        require(jpeg != null || !description.isNullOrBlank()) { "A photo or a description is required" }
        return call { estimateMealRequest(jpeg, description) }
    }

    private suspend fun estimateMealRequest(jpeg: ByteArray?, description: String?): MealScanResponseDto =
        authorized { token ->
            client.post("$baseUrl/api/meals/scan") {
                bearerAuth(token)
                setBody(MultiPartFormDataContent(formData {
                    if (jpeg != null) {
                        append("photo", jpeg, Headers.build {
                            append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                            append(HttpHeaders.ContentDisposition, "filename=\"meal.jpg\"")
                        })
                    }
                    if (!description.isNullOrBlank()) {
                        // Explicit charset: without it the server would read the part as ISO-8859-1.
                        append("description", description, Headers.build {
                            append(HttpHeaders.ContentType, "text/plain; charset=UTF-8")
                        })
                    }
                }))
            }
        }.bodyOrThrow()

    /** The product with this barcode (digits only). */
    suspend fun lookupBarcode(barcode: String): BarcodeLookupDto {
        require(barcode.isNotEmpty() && barcode.all { it in '0'..'9' }) { "A barcode is digits only" }
        return call {
            authorized { token -> client.get("$baseUrl/api/foods/barcode/$barcode") { bearerAuth(token) } }.bodyOrThrow()
        }
    }

    /**
     * Sends a request with the current access token. If the server rejects the token (expired),
     * asks [tokenRefresher] for a new one and sends the request once more.
     */
    private suspend fun authorized(send: suspend (token: String) -> HttpResponse): HttpResponse {
        val token = tokenProvider() ?: throw ApiException.Unauthorized()
        val response = send(token)
        if (response.status != HttpStatusCode.Unauthorized && response.status != HttpStatusCode.Forbidden) return response
        val refresher = tokenRefresher ?: return response
        if (!refresher(token)) return response
        val fresh = tokenProvider() ?: throw ApiException.Unauthorized()
        return send(fresh)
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

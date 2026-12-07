package com.odyssey.fitnessapp.data.auth

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.AuthResponseDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.RefreshRequestDto
import com.odyssey.fitnessapp.data.remote.UserDto
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.db.FitnessDatabase
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The phone renews an expired access token by itself, once, and only gives up when the server says so. */
class TokenRefreshTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
    private val user = UserDto("u-1", "a@b.c", "kg")

    /** The server's view: which access token is currently valid, and which refresh token. */
    @Volatile private var validAccess = "access-1"
    @Volatile private var validRefresh = "refresh-1"
    /** What /api/auth/refresh does: rotate, refuse (401), or fail like a dead network. */
    @Volatile private var refreshMode = "rotate"
    private val refreshCalls = AtomicInteger()
    private val logouts = mutableListOf<String>()
    private val store = MemoryStore()

    @AfterTest
    fun close() = driver.close()

    private class MemoryStore : TokenStore {
        @Volatile var value: String? = null
        override suspend fun read() = value
        override suspend fun write(token: String) { value = token }
        override suspend fun clear() { value = null }
    }

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun setUp(): AuthRepository {
        val auth = AuthRepository(store, LocalDatabase(driver, Dispatchers.IO, tempPhotoDirectory()))
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/auth/login" -> json(ApiJson.encodeToString(AuthResponseDto(validAccess, validRefresh, 900)))
                "/api/auth/refresh" -> {
                    refreshCalls.incrementAndGet()
                    delay(50) // long enough for parallel requests to pile up behind it
                    val sent = ApiJson.decodeFromString<RefreshRequestDto>(String(request.body.toByteArray())).refreshToken
                    when {
                        refreshMode == "offline" -> throw java.io.IOException("network down")
                        refreshMode == "refuse" || sent != validRefresh -> respondError(HttpStatusCode.Unauthorized)
                        else -> {
                            val n = refreshCalls.get() + 1
                            validAccess = "access-$n"
                            validRefresh = "refresh-$n"
                            json(ApiJson.encodeToString(AuthResponseDto(validAccess, validRefresh, 900)))
                        }
                    }
                }
                "/api/auth/logout" -> {
                    logouts += ApiJson.decodeFromString<RefreshRequestDto>(String(request.body.toByteArray())).refreshToken
                    respond("", HttpStatusCode.NoContent)
                }
                "/api/users/me" ->
                    // Spring answers 403 to an expired token.
                    if (request.headers[HttpHeaders.Authorization] == "Bearer $validAccess") json(ApiJson.encodeToString(user))
                    else respondError(HttpStatusCode.Forbidden)
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        auth.api = FitnessApi("http://test", tokenProvider = { auth.currentToken() }, engine = engine,
            tokenRefresher = { auth.refreshAfterRejection(it) })
        return auth
    }

    private suspend fun signedIn(): AuthRepository = setUp().also { it.login("a@b.c", "password1") }

    private fun expireAccessToken() {
        validAccess = "access-expired-on-server"
    }

    @Test
    fun anExpiredAccessTokenIsRenewedAndTheRequestRetried(): Unit = runBlocking {
        val auth = signedIn()
        expireAccessToken()

        assertEquals(user, auth.api.updateWeightUnitProbe())
        assertEquals(1, refreshCalls.get())
        assertEquals(validAccess, auth.currentToken())
        // Persisted: a restart keeps the renewed session.
        val restarted = setUp().also { it.restore() }
        assertEquals(AuthState.SignedIn(user.email), restarted.state.value)
        assertEquals(validAccess, restarted.currentToken())
    }

    @Test
    fun requestsRejectedTogetherShareOneRefresh(): Unit = runBlocking {
        val auth = signedIn()
        expireAccessToken()

        val results = (1..5).map { async(Dispatchers.Default) { auth.api.updateWeightUnitProbe() } }.awaitAll()

        assertEquals(List(5) { user }, results)
        assertEquals(1, refreshCalls.get())
    }

    @Test
    fun aRefusedRefreshMeansSigningInAgain(): Unit = runBlocking {
        val auth = signedIn()
        expireAccessToken()
        refreshMode = "refuse"

        assertFailsWith<ApiException.Unauthorized> { auth.api.updateWeightUnitProbe() }
    }

    @Test
    fun beingOfflineDuringARefreshKeepsTheSession(): Unit = runBlocking {
        val auth = signedIn()
        val before = store.value
        expireAccessToken()
        refreshMode = "offline"

        assertFailsWith<ApiException.Network> { auth.api.updateWeightUnitProbe() }
        assertEquals(before, store.value)
        assertEquals(AuthState.SignedIn(user.email), auth.state.value)
    }

    @Test
    fun aTokenStoredByAnOlderVersionStillWorksUntilItExpires(): Unit = runBlocking {
        signedIn()
        store.value = validAccess // the bare token earlier versions stored
        val auth = setUp().also { it.restore() }

        assertEquals(user, auth.api.updateWeightUnitProbe())
        expireAccessToken()
        // No refresh token to renew it with: sign in again.
        assertFailsWith<ApiException.Unauthorized> { auth.api.updateWeightUnitProbe() }
        assertEquals(0, refreshCalls.get())
    }

    @Test
    fun signingOutEndsTheSessionOnTheServer(): Unit = runBlocking {
        val auth = signedIn()
        val refresh = validRefresh

        auth.signOut(discardLocalData = false)

        assertEquals(listOf(refresh), logouts)
        assertNull(auth.currentToken())
        assertNull(store.value)
    }

    /** Any authorized request: PATCH /api/users/me answers with the user. */
    private suspend fun FitnessApi.updateWeightUnitProbe(): UserDto = updateWeightUnit("kg")
}

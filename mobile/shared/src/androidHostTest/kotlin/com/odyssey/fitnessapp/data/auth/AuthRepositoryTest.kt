package com.odyssey.fitnessapp.data.auth

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.AuthResponseDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.UserDto
import com.odyssey.fitnessapp.db.FitnessDatabase
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class AuthRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
    private val user = UserDto("u-1", "a@b.c", "kg")
    private val meAuthorizations = mutableListOf<String?>()

    @AfterTest
    fun close() = driver.close()

    private fun repository(): AuthRepository {
        val auth = AuthRepository(InMemoryTokenStore(), LocalDatabase(driver, Dispatchers.IO, tempPhotoDirectory()))
        // Wired exactly as in AppContainer: the API reads its token back from the repository.
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/auth/register" -> json(ApiJson.encodeToString(AuthResponseDto("fresh-token")), HttpStatusCode.Created)
                "/api/auth/login" -> json(ApiJson.encodeToString(AuthResponseDto("fresh-token")), HttpStatusCode.OK)
                "/api/users/me" -> {
                    meAuthorizations += request.headers[HttpHeaders.Authorization]
                    json(ApiJson.encodeToString(user), HttpStatusCode.OK)
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        auth.api = FitnessApi("http://test", tokenProvider = { auth.currentToken() }, engine = engine)
        return auth
    }

    /** Real time, not the test scheduler's: a deadlock must fail the test instead of hanging it. */
    private suspend fun <T> completesQuickly(block: suspend () -> T): T =
        withContext(Dispatchers.Default) { withTimeout(5.seconds) { block() } }

    @Test
    fun registeringSignsInWithoutDeadlocking() = runTest {
        val auth = repository()

        completesQuickly { auth.register(" a@b.c ", "password1") }

        assertEquals(AuthState.SignedIn(user.email), auth.state.value)
        assertEquals(listOf<String?>("Bearer fresh-token"), meAuthorizations)
        assertEquals("fresh-token", auth.currentToken())
    }

    @Test
    fun loggingInSignsInWithoutDeadlocking() = runTest {
        val auth = repository()

        completesQuickly { auth.login("a@b.c", "password1") }

        assertEquals(AuthState.SignedIn(user.email), auth.state.value)
        assertEquals("fresh-token", auth.currentToken())
    }

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.json(body: String, status: HttpStatusCode) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private class InMemoryTokenStore : TokenStore {
        private var token: String? = null
        override suspend fun read() = token
        override suspend fun write(token: String) {
            this.token = token
        }
        override suspend fun clear() {
            token = null
        }
    }
}

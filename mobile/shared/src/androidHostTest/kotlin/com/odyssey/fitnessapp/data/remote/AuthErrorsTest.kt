package com.odyssey.fitnessapp.data.remote

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The server's sign-up allowlist (403) and login limit (429), as the sign-in screen sees them. */
class AuthErrorsTest {

    private fun api(status: HttpStatusCode, retryAfter: String? = null) = FitnessApi(
        "http://test",
        tokenProvider = { null },
        engine = MockEngine {
            val headers = buildMap {
                put(HttpHeaders.ContentType, listOf("application/json"))
                if (retryAfter != null) put(HttpHeaders.RetryAfter, listOf(retryAfter))
            }
            respond("""{"message":"refused"}""", status, headersOf(*headers.toList().toTypedArray()))
        },
    )

    @Test
    fun registrationRefusedIsNotReportedAsWrongPassword() = runTest {
        assertFailsWith<ApiException.RegistrationClosed> {
            api(HttpStatusCode.Forbidden).register("stranger@x.test", "password-1")
        }
    }

    @Test
    fun loginLimitCarriesTheWait() = runTest {
        val e = assertFailsWith<ApiException.TooManyAttempts> {
            api(HttpStatusCode.TooManyRequests, retryAfter = "125").login("me@x.test", "password-1")
        }
        assertEquals(125, e.retryAfterSeconds)
    }

    @Test
    fun loginLimitWithoutAUsableRetryAfter() = runTest {
        val e = assertFailsWith<ApiException.TooManyAttempts> {
            api(HttpStatusCode.TooManyRequests, retryAfter = "Wed, 21 Oct 2026 07:28:00 GMT").login("me@x.test", "p")
        }
        assertNull(e.retryAfterSeconds)
    }
}

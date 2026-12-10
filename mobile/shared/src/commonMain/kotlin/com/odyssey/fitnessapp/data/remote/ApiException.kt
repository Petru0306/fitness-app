package com.odyssey.fitnessapp.data.remote

/** Failures the UI and the sync engine react to differently. */
sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The token is missing, expired or revoked: the user has to sign in again. */
    class Unauthorized : ApiException("Not authenticated")

    class InvalidCredentials : ApiException("Wrong email or password")

    class EmailTaken : ApiException("An account with this email already exists")

    /** The server only lets listed emails sign up. */
    class RegistrationClosed : ApiException("Registration is not open for this email")

    /** Too many wrong passwords recently; [retryAfterSeconds] from the server, null if it gave none. */
    class TooManyAttempts(val retryAfterSeconds: Long?) : ApiException("Too many failed sign-in attempts")

    class Validation(val fieldErrors: Map<String, String>) : ApiException("Validation failed: $fieldErrors")

    /** No connection, DNS failure, timeout: the request never got a usable answer. */
    class Network(cause: Throwable) : ApiException("Network unavailable", cause)

    class Server(val status: Int) : ApiException("Server error ($status)")
}

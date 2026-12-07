package com.odyssey.fitnessapp.data.auth

/**
 * Persists the session (access + refresh token, as one string) in the platform's secure storage
 * (Android Keystore-encrypted preferences, iOS Keychain).
 */
interface TokenStore {
    suspend fun read(): String?
    suspend fun write(token: String)
    suspend fun clear()
}

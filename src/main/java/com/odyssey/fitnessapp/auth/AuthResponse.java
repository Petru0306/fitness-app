package com.odyssey.fitnessapp.auth;

/**
 * @param token            the access token (JWT) for the Authorization header; short-lived
 * @param refreshToken     exchanged at {@code POST /api/auth/refresh} for a new pair; single use
 * @param expiresInSeconds lifetime of {@code token}
 */
public record AuthResponse(String token, String refreshToken, long expiresInSeconds) {
}

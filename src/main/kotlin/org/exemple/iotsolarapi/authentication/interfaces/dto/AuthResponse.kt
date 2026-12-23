package org.exemple.iotsolarapi.authentication.interfaces.dto

/**
 * A new session, or a refreshed one.
 *
 * @param token the access token, to send as `Authorization: Bearer <token>`.
 * @param refreshToken single use: a refresh returns a new one, and the old one stops working.
 * @param expiresIn lifetime of [token], in seconds.
 * @param refreshExpiresIn lifetime of [refreshToken], in seconds.
 */
data class AuthResponse(
	val token: String,
	val refreshToken: String,
	val type: String = "Bearer",
	val expiresIn: Long,
	val refreshExpiresIn: Long,
	val username: String
)

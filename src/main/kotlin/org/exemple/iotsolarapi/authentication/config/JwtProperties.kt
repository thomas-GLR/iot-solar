package org.exemple.iotsolarapi.authentication.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * Token settings, from the `security.jwt.*` properties.
 *
 * @param secretKey base64 HMAC key used to sign the access tokens: at least 256 bits once decoded.
 * @param issuer `iss` claim written into, and required from, every access token.
 * @param audience `aud` claim written into, and required from, every access token.
 * @param accessTokenTtl lifetime of an access token. Keep it short: an access token cannot be revoked one by one.
 * @param refreshTokenTtl lifetime of one refresh token. Each refresh gives a new one.
 * @param refreshFamilyMaxTtl maximum time since the login: after it the user has to log in again.
 */
@ConfigurationProperties("security.jwt")
data class JwtProperties(
	val secretKey: String,
	val issuer: String = "iot-solar-api",
	val audience: String = "iot-solar-app",
	val accessTokenTtl: Duration = Duration.ofMinutes(15),
	val refreshTokenTtl: Duration = Duration.ofDays(30),
	val refreshFamilyMaxTtl: Duration = Duration.ofDays(90)
)

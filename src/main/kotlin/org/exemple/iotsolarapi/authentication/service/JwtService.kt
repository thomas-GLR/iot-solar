package org.exemple.iotsolarapi.authentication.service

import io.jsonwebtoken.JwtException
import io.jsonwebtoken.JwtParser
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.io.Decoders
import io.jsonwebtoken.security.Keys
import org.exemple.iotsolarapi.authentication.config.JwtProperties
import org.exemple.iotsolarapi.users.dao.model.User
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.util.Date
import java.util.UUID
import javax.crypto.SecretKey

/**
 * The claims of a valid access token.
 */
data class AccessTokenClaims(
	val username: String,
	val tokenVersion: Int,
	val expiresAt: Instant,
	val tokenId: String
)

/**
 * Issues and checks the access tokens: short-lived JWTs signed with HS256.
 *
 * Refresh tokens are not JWTs: see [RefreshTokenService].
 */
@Service
class JwtService(
	private val properties: JwtProperties,
	private val clock: Clock
) {
	private val signingKey: SecretKey = buildKey(properties.secretKey)

	private val parser: JwtParser = Jwts.parser()
		.verifyWith(signingKey)
		.requireIssuer(properties.issuer)
		.requireAudience(properties.audience)
		.clockSkewSeconds(CLOCK_SKEW_SECONDS)
		.clock { Date.from(clock.instant()) }
		.build()

	val accessTokenTtlSeconds: Long
		get() = properties.accessTokenTtl.seconds

	fun generateAccessToken(user: User): String {
		val now = clock.instant()

		return Jwts.builder()
			.header().type(JWT_HEADER_TYPE).and()
			.id(UUID.randomUUID().toString())
			.issuer(properties.issuer)
			.audience().add(properties.audience).and()
			.subject(user.username)
			.issuedAt(Date.from(now))
			.expiration(Date.from(now.plus(properties.accessTokenTtl)))
			.claim(TYPE_CLAIM, ACCESS_TYPE)
			.claim(VERSION_CLAIM, user.tokenVersion)
			.signWith(signingKey, Jwts.SIG.HS256)
			.compact()
	}

	/**
	 * @return the claims, or `null` when the token is not a valid, unexpired access token issued by this API.
	 */
	fun parseAccessToken(token: String): AccessTokenClaims? {
		val claims = try {
			parser.parseSignedClaims(token).payload
		} catch (e: JwtException) {
			return null
		} catch (e: IllegalArgumentException) {
			return null
		}

		if (claims[TYPE_CLAIM] != ACCESS_TYPE) {
			return null
		}

		val username = claims.subject ?: return null
		val version = (claims[VERSION_CLAIM] as? Number)?.toInt() ?: return null
		val expiration = claims.expiration ?: return null
		val tokenId = claims.id ?: return null

		return AccessTokenClaims(username, version, expiration.toInstant(), tokenId)
	}

	companion object {
		const val TYPE_CLAIM = "typ"
		const val ACCESS_TYPE = "access"
		const val VERSION_CLAIM = "ver"

		private const val JWT_HEADER_TYPE = "JWT"
		private const val CLOCK_SKEW_SECONDS = 30L
		private const val MIN_KEY_BYTES = 32

		/**
		 * Decode the key once, at startup: a missing or weak key stops the application instead of failing later.
		 */
		private fun buildKey(base64Secret: String): SecretKey {
			check(base64Secret.isNotBlank()) {
				"security.jwt.secret-key is empty: set SECRET_JWT_TOKEN (generate it with `openssl rand -base64 64`)"
			}

			val bytes = try {
				Decoders.BASE64.decode(base64Secret.trim())
			} catch (e: RuntimeException) {
				throw IllegalStateException("security.jwt.secret-key is not valid base64", e)
			}

			check(bytes.size >= MIN_KEY_BYTES) {
				"security.jwt.secret-key is too short: ${bytes.size * 8} bits, at least ${MIN_KEY_BYTES * 8} required"
			}

			return Keys.hmacShaKeyFor(bytes)
		}
	}
}

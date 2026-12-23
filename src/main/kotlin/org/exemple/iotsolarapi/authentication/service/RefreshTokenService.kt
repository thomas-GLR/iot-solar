package org.exemple.iotsolarapi.authentication.service

import org.exemple.iotsolarapi.authentication.config.JwtProperties
import org.exemple.iotsolarapi.authentication.dao.model.RefreshToken
import org.exemple.iotsolarapi.authentication.dao.repository.RefreshTokenRepository
import org.exemple.iotsolarapi.exception.InvalidTokenException
import org.exemple.iotsolarapi.users.dao.model.User
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.HexFormat
import java.util.UUID

/**
 * A refresh token just issued. [value] is given to the client once and never stored.
 */
data class IssuedRefreshToken(val value: String, val expiresAt: Instant)

/**
 * The result of a refresh: the owner of the token and the refresh token that replaces it.
 */
data class RefreshTokenRotation(val user: User, val refreshToken: IssuedRefreshToken)

/**
 * Opaque refresh tokens, stored hashed, rotated on each use, with reuse detection.
 *
 * Follows the OAuth 2.0 Security Best Current Practice (RFC 9700, section 4.14).
 */
@Service
class RefreshTokenService(
	private val repository: RefreshTokenRepository,
	private val properties: JwtProperties,
	private val clock: Clock
) {
	private val logger = LoggerFactory.getLogger(RefreshTokenService::class.java)
	private val random = SecureRandom()

	/**
	 * Start a new family: called at login.
	 */
	@Transactional
	fun issue(user: User): IssuedRefreshToken {
		val now = clock.instant()
		return create(user, UUID.randomUUID(), now.plus(properties.refreshFamilyMaxTtl), now).second
	}

	/**
	 * Exchange a refresh token for a new one. The token received cannot be used again.
	 *
	 * Not rolled back on [InvalidTokenException]: the family revoked on a reuse must stay revoked.
	 *
	 * @throws InvalidTokenException if the token is unknown, expired, revoked or already used.
	 */
	@Transactional(noRollbackFor = [InvalidTokenException::class])
	fun rotate(rawToken: String): RefreshTokenRotation {
		val now = clock.instant()
		val current = repository.findByTokenHashForUpdate(hash(rawToken)).orElseThrow {
			InvalidTokenException("Unknown refresh token")
		}

		if (current.isRevoked()) {
			// A token already used or revoked comes back: it may have been stolen. Cut off the whole login.
			repository.revokeFamily(current.familyId, now)
			logger.warn(
				"Refresh token reuse detected for user id {}: family {} revoked",
				current.user.id, current.familyId
			)
			throw InvalidTokenException("Refresh token reused")
		}

		if (current.isExpired(now)) {
			current.revokedAt = now
			throw InvalidTokenException("Refresh token expired")
		}

		val (next, issued) = create(current.user, current.familyId, current.familyExpiresAt, now)
		current.revokedAt = now
		current.replacedById = next.id

		return RefreshTokenRotation(current.user, issued)
	}

	/**
	 * Logout of one device: revoke the family of this token. Does nothing if the token is unknown.
	 */
	@Transactional
	fun revokeFamily(rawToken: String) {
		repository.findByTokenHash(hash(rawToken)).ifPresent {
			repository.revokeFamily(it.familyId, clock.instant())
		}
	}

	/**
	 * Logout of every device of this user.
	 */
	@Transactional
	fun revokeAll(user: User) {
		val userId = user.id ?: return
		repository.revokeAllForUser(userId, clock.instant())
	}

	/**
	 * Delete the tokens expired for more than a day. A token that comes back after that is just unknown.
	 */
	@Scheduled(cron = "0 30 3 * * *")
	@Transactional
	fun purgeExpired() {
		val deleted = repository.deleteExpiredBefore(clock.instant().minus(PURGE_DELAY))
		logger.debug("{} expired refresh tokens deleted", deleted)
	}

	private fun create(
		user: User,
		familyId: UUID,
		familyExpiresAt: Instant,
		now: Instant
	): Pair<RefreshToken, IssuedRefreshToken> {
		val rawToken = newRawToken()
		val expiresAt = minOf(now.plus(properties.refreshTokenTtl), familyExpiresAt)

		val saved = repository.save(
			RefreshToken(
				user = user,
				tokenHash = hash(rawToken),
				familyId = familyId,
				createdAt = now,
				expiresAt = expiresAt,
				familyExpiresAt = familyExpiresAt
			)
		)

		return saved to IssuedRefreshToken(rawToken, expiresAt)
	}

	private fun newRawToken(): String {
		val bytes = ByteArray(TOKEN_BYTES)
		random.nextBytes(bytes)
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
	}

	companion object {
		private const val TOKEN_BYTES = 32
		private val PURGE_DELAY: Duration = Duration.ofDays(1)

		fun hash(rawToken: String): String {
			val digest = MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(Charsets.UTF_8))
			return HexFormat.of().formatHex(digest)
		}
	}
}

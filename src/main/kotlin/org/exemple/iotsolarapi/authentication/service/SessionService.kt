package org.exemple.iotsolarapi.authentication.service

import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration

/**
 * Opens and closes the sessions of a user: a session is an access token plus a family of refresh tokens.
 */
@Service
class SessionService(
	private val jwtService: JwtService,
	private val refreshTokenService: RefreshTokenService,
	private val userRepository: UserRepository,
	private val clock: Clock
) {

	/**
	 * Start a new session (new refresh token family).
	 */
	fun open(user: User): AuthResponse = response(user, refreshTokenService.issue(user))

	/**
	 * Build the response for a refresh token that was just rotated.
	 */
	fun response(user: User, refreshToken: IssuedRefreshToken): AuthResponse =
		AuthResponse(
			token = jwtService.generateAccessToken(user),
			refreshToken = refreshToken.value,
			expiresIn = jwtService.accessTokenTtlSeconds,
			refreshExpiresIn = Duration.between(clock.instant(), refreshToken.expiresAt).seconds,
			username = user.username!!
		)

	/**
	 * End every session of the user, on every device: its refresh tokens are revoked,
	 * and its access tokens stop working at once.
	 */
	@Transactional
	fun revokeAll(user: User) {
		user.bumpTokenVersion()
		userRepository.save(user)
		refreshTokenService.revokeAll(user)
	}
}

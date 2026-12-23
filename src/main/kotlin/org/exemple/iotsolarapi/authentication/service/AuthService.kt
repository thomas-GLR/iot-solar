package org.exemple.iotsolarapi.authentication.service

import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.roles.dao.model.RoleName
import org.exemple.iotsolarapi.roles.dao.repository.RoleRepository
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.AuthenticationException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException

@Service
class AuthService(
	private val authenticationManager: AuthenticationManager,
	private val userRepository: UserRepository,
	private val passwordEncoder: PasswordEncoder,
	private val roleRepository: RoleRepository,
	private val refreshTokenService: RefreshTokenService,
	private val sessionService: SessionService,
	private val rateLimiter: AuthRateLimiter
) {

	fun login(username: String, password: String, clientIp: String): AuthResponse {
		rateLimiter.checkLogin(username, clientIp)

		try {
			if (!PasswordPolicy.fitsBcrypt(password)) {
				throw BadCredentialsException("Password longer than ${PasswordPolicy.MAX_BYTES} bytes")
			}
			authenticationManager.authenticate(UsernamePasswordAuthenticationToken(username, password))
		} catch (e: AuthenticationException) {
			rateLimiter.loginFailed(username, clientIp)
			throw e
		}

		rateLimiter.loginSucceeded(username, clientIp)

		val user = userRepository.findByUsername(username).orElseThrow {
			BadCredentialsException("User removed during login")
		}
		return sessionService.open(user)
	}

	fun register(username: String, password: String, clientIp: String): AuthResponse {
		rateLimiter.checkRequest("register", clientIp)
		PasswordPolicy.validate(password)

		if (userRepository.findByUsername(username).isPresent) {
			throw userAlreadyExists()
		}

		val roleNew = roleRepository.findByName(RoleName.ROLE_NEW).orElseThrow {
			IllegalStateException("Role ${RoleName.ROLE_NEW} is missing")
		}

		val newUser = User(
			username = username,
			password = passwordEncoder.encode(password),
			roles = mutableSetOf(roleNew)
		)

		val saved = try {
			userRepository.saveAndFlush(newUser)
		} catch (e: DataIntegrityViolationException) {
			// Two registrations of the same username at the same time.
			throw userAlreadyExists()
		}

		return sessionService.open(saved)
	}

	/**
	 * @throws org.exemple.iotsolarapi.exception.InvalidTokenException if the refresh token cannot be used.
	 */
	fun refresh(refreshToken: String, clientIp: String): AuthResponse {
		rateLimiter.checkRequest("refresh", clientIp)
		val rotation = refreshTokenService.rotate(refreshToken)
		return sessionService.response(rotation.user, rotation.refreshToken)
	}

	/**
	 * Logout of this device. Idempotent: an unknown or already revoked token is not an error.
	 */
	fun logout(refreshToken: String) {
		refreshTokenService.revokeFamily(refreshToken)
	}

	/**
	 * Logout of every device of the connected user.
	 */
	fun logoutEverywhere(username: String) {
		val user = userRepository.findByUsername(username).orElseThrow {
			BadCredentialsException("Connected user not found")
		}
		sessionService.revokeAll(user)
	}

	private fun userAlreadyExists() =
		ResponseStatusException(HttpStatus.CONFLICT, "L'utilisateur existe déjà")
}

package org.exemple.iotsolarapi.users.service

import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.authentication.service.AuthRateLimiter
import org.exemple.iotsolarapi.authentication.service.PasswordPolicy
import org.exemple.iotsolarapi.authentication.service.SessionService
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.exemple.iotsolarapi.users.interfaces.ChangePasswordRequestDto
import org.springframework.http.HttpStatus
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException


@Service
class UserService(
	val userRepository: UserRepository,
	val passwordEncoder: PasswordEncoder,
	private val sessionService: SessionService,
	private val rateLimiter: AuthRateLimiter
) {

	@Transactional
	fun updatePassword(
		currentUser: UserDetails,
		changePasswordRequestDto: ChangePasswordRequestDto
	): AuthResponse {
		val user = userRepository.findByUsername(currentUser.username).orElseThrow {
			UsernameNotFoundException("Connected user not found")
		}

		rateLimiter.checkPasswordChange(currentUser.username)

		val currentPassword = changePasswordRequestDto.currentPassword
		if (!PasswordPolicy.fitsBcrypt(currentPassword) || !passwordEncoder.matches(currentPassword, user.password)) {
			rateLimiter.passwordChangeFailed(currentUser.username)
			throw ResponseStatusException(HttpStatus.FORBIDDEN, "Mot de passe actuel incorrect")
		}
		rateLimiter.passwordChangeSucceeded(currentUser.username)

		PasswordPolicy.validate(changePasswordRequestDto.newPassword)

		user.setPassword(passwordEncoder.encode(changePasswordRequestDto.newPassword))
		sessionService.revokeAll(user)

		return sessionService.open(user)
	}
}

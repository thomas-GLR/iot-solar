package org.exemple.iotsolarapi.authentication

import org.exemple.iotsolarapi.admin.service.AdminService
import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.authentication.service.AuthRateLimiter
import org.exemple.iotsolarapi.authentication.service.SessionService
import org.exemple.iotsolarapi.roles.dao.repository.RoleRepository
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.exemple.iotsolarapi.users.interfaces.ChangePasswordRequestDto
import org.exemple.iotsolarapi.users.service.UserService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.web.server.ResponseStatusException
import java.util.Optional
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.springframework.security.core.userdetails.User as SpringUser

/**
 * Password reset, password change and role removal must close every session of the user.
 */
class SessionRevocationTest {

	private val encoder = BCryptPasswordEncoder(4)
	private val userRepository = mock<UserRepository>()
	private val sessionService = mock<SessionService>()
	private val user = User(id = 7, username = "alice", password = encoder.encode("old-password-123"))

	init {
		whenever(userRepository.findById(7)).thenReturn(Optional.of(user))
		whenever(userRepository.findByUsername("alice")).thenReturn(Optional.of(user))
	}

	private val adminService = AdminService(userRepository, encoder, mock<RoleRepository>(), sessionService)
	private val userService = UserService(userRepository, encoder, sessionService, AuthRateLimiter(MutableClock()))
	private val alice = SpringUser("alice", "", emptyList())

	@Test
	fun `admin reset sets a random password, never an empty one, and closes the sessions`() {
		val temporary = adminService.resetPassword(7)

		assertTrue(temporary.length >= 20)
		assertTrue(encoder.matches(temporary, user.password))
		assertFalse(encoder.matches("", user.password))
		assertFalse(encoder.matches("old-password-123", user.password))
		verify(sessionService).revokeAll(user)
	}

	@Test
	fun `two resets give two different passwords`() {
		assertTrue(adminService.resetPassword(7) != adminService.resetPassword(7))
	}

	@Test
	fun `clearing the roles closes the sessions`() {
		adminService.clearRoles(7)

		assertTrue(user.roles.isEmpty())
		verify(sessionService).revokeAll(user)
	}

	@Test
	fun `an unknown user gives 404`() {
		whenever(userRepository.findById(99)).thenReturn(Optional.empty())

		val error = assertThrows<ResponseStatusException> { adminService.resetPassword(99) }
		assertEquals(404, error.statusCode.value())
	}

	@Test
	fun `a password change closes every session and opens a new one for this device`() {
		val newSession = mock<AuthResponse>()
		whenever(sessionService.open(user)).thenReturn(newSession)

		val response = userService.updatePassword(alice, ChangePasswordRequestDto("old-password-123", "new-password-456"))

		assertSame(newSession, response)
		assertTrue(encoder.matches("new-password-456", user.password))
		verify(sessionService).revokeAll(user)
	}

	@Test
	fun `a wrong current password changes nothing`() {
		val before = user.password

		val error = assertThrows<ResponseStatusException> {
			userService.updatePassword(alice, ChangePasswordRequestDto("wrong", "new-password-456"))
		}

		assertEquals(403, error.statusCode.value())
		assertEquals(before, user.password)
		verify(sessionService, never()).revokeAll(any())
	}

	@Test
	fun `a one character new password is accepted`() {
		userService.updatePassword(alice, ChangePasswordRequestDto("old-password-123", "x"))

		assertTrue(encoder.matches("x", user.password))
		verify(sessionService).revokeAll(user)
	}

	@Test
	fun `an empty new password is refused`() {
		val error = assertThrows<ResponseStatusException> {
			userService.updatePassword(alice, ChangePasswordRequestDto("old-password-123", ""))
		}

		assertEquals(400, error.statusCode.value())
		verify(sessionService, never()).revokeAll(any())
	}

	@Test
	fun `a new password longer than 72 bytes is refused with 400, not 500`() {
		val error = assertThrows<ResponseStatusException> {
			userService.updatePassword(alice, ChangePasswordRequestDto("old-password-123", "é".repeat(37)))
		}

		assertEquals(400, error.statusCode.value())
	}
}

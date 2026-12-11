package org.exemple.iotsolarapi.authentication

import org.exemple.iotsolarapi.authentication.service.AuthRateLimiter
import org.exemple.iotsolarapi.exception.TooManyRequestsException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import kotlin.test.assertEquals

class AttemptLimiterTest {

	private val clock = MutableClock()
	private val limiter = AuthRateLimiter(clock)

	@Test
	fun `five failed logins block this user from this IP for 15 minutes`() {
		repeat(5) { limiter.loginFailed("alice", "1.1.1.1") }

		val error = assertThrows<TooManyRequestsException> { limiter.checkLogin("alice", "1.1.1.1") }
		assertEquals(Duration.ofMinutes(15), error.retryAfter)

		clock.advance(Duration.ofMinutes(15))
		assertDoesNotThrow { limiter.checkLogin("alice", "1.1.1.1") }
	}

	@Test
	fun `the block does not lock the user out from another IP`() {
		repeat(5) { limiter.loginFailed("alice", "1.1.1.1") }

		assertDoesNotThrow { limiter.checkLogin("alice", "2.2.2.2") }
	}

	@Test
	fun `usernames are compared case insensitively`() {
		repeat(5) { limiter.loginFailed("Alice", "1.1.1.1") }

		assertThrows<TooManyRequestsException> { limiter.checkLogin("alice", "1.1.1.1") }
	}

	@Test
	fun `a successful login resets the counter`() {
		repeat(4) { limiter.loginFailed("alice", "1.1.1.1") }
		limiter.loginSucceeded("alice", "1.1.1.1")
		repeat(4) { limiter.loginFailed("alice", "1.1.1.1") }

		assertDoesNotThrow { limiter.checkLogin("alice", "1.1.1.1") }
	}

	@Test
	fun `twenty failed logins on any usernames block the IP`() {
		repeat(20) { limiter.loginFailed("user$it", "1.1.1.1") }

		assertThrows<TooManyRequestsException> { limiter.checkLogin("someone-else", "1.1.1.1") }
	}

	@Test
	fun `register and refresh are limited to 20 calls per minute and per IP`() {
		repeat(20) { limiter.checkRequest("refresh", "1.1.1.1") }

		assertThrows<TooManyRequestsException> { limiter.checkRequest("refresh", "1.1.1.1") }
		assertDoesNotThrow { limiter.checkRequest("register", "1.1.1.1") }

		clock.advance(Duration.ofMinutes(1))
		assertDoesNotThrow { limiter.checkRequest("refresh", "1.1.1.1") }
	}

	@Test
	fun `password changes are limited per user`() {
		repeat(5) { limiter.passwordChangeFailed("alice") }

		assertThrows<TooManyRequestsException> { limiter.checkPasswordChange("alice") }
		assertDoesNotThrow { limiter.checkPasswordChange("bob") }
	}
}

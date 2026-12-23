package org.exemple.iotsolarapi.authentication

import org.exemple.iotsolarapi.authentication.config.JwtProperties
import org.exemple.iotsolarapi.authentication.dao.model.RefreshToken
import org.exemple.iotsolarapi.authentication.dao.repository.RefreshTokenRepository
import org.exemple.iotsolarapi.authentication.service.RefreshTokenService
import org.exemple.iotsolarapi.exception.InvalidTokenException
import org.exemple.iotsolarapi.users.dao.model.User
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Duration
import java.util.Optional
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class RefreshTokenServiceTest {

	private val clock = MutableClock()
	private val repository = mock<RefreshTokenRepository>()
	private val service = RefreshTokenService(repository, JwtProperties(secretKey = TEST_SECRET), clock)
	private val user = User(id = 1, username = "alice", password = "hash")

	/** Saved tokens, by hash: stands for the table. */
	private val stored = mutableMapOf<String, RefreshToken>()
	private var nextId = 1L

	init {
		whenever(repository.save(any<RefreshToken>())).thenAnswer {
			val token = it.getArgument<RefreshToken>(0)
			token.id = nextId++
			stored[token.tokenHash] = token
			token
		}
		whenever(repository.findByTokenHashForUpdate(any())).thenAnswer {
			Optional.ofNullable(stored[it.getArgument<String>(0)])
		}
	}

	@Test
	fun `only the hash of the token is stored`() {
		val issued = service.issue(user)

		val saved = stored.values.single()
		assertEquals(RefreshTokenService.hash(issued.value), saved.tokenHash)
		assertNotEquals(issued.value, saved.tokenHash)
		assertEquals(clock.now.plus(Duration.ofDays(30)), saved.expiresAt)
		assertEquals(clock.now.plus(Duration.ofDays(90)), saved.familyExpiresAt)
	}

	@Test
	fun `a refresh revokes the token used and gives a new one in the same family`() {
		val issued = service.issue(user)
		val first = stored.values.single()

		clock.advance(Duration.ofDays(1))
		val rotation = service.rotate(issued.value)

		assertSame(user, rotation.user)
		assertNotEquals(issued.value, rotation.refreshToken.value)
		val second = stored.getValue(RefreshTokenService.hash(rotation.refreshToken.value))
		assertEquals(first.familyId, second.familyId)
		assertEquals(clock.now, first.revokedAt)
		assertEquals(second.id, first.replacedById)
		assertNull(second.revokedAt)
	}

	@Test
	fun `a token used twice revokes the whole family`() {
		val issued = service.issue(user)
		val family = stored.values.single().familyId
		service.rotate(issued.value)

		assertThrows<InvalidTokenException> { service.rotate(issued.value) }

		verify(repository).revokeFamily(eq(family), any())
	}

	@Test
	fun `an unknown token is refused`() {
		assertThrows<InvalidTokenException> { service.rotate("unknown") }
	}

	@Test
	fun `an expired token is refused and not replaced`() {
		val issued = service.issue(user)

		clock.advance(Duration.ofDays(30))

		assertThrows<InvalidTokenException> { service.rotate(issued.value) }
		assertEquals(1, stored.size)
		verify(repository, never()).revokeFamily(any(), any())
	}

	@Test
	fun `a session cannot be refreshed past the family maximum lifetime`() {
		var token = service.issue(user).value

		// Refresh every 29 days: each token is still valid, but the session started 90 days ago at most.
		repeat(3) {
			clock.advance(Duration.ofDays(29))
			token = service.rotate(token).refreshToken.value
		}
		val last = stored.getValue(RefreshTokenService.hash(token))
		assertEquals(last.familyExpiresAt, last.expiresAt)

		clock.advance(Duration.ofDays(3))
		assertThrows<InvalidTokenException> { service.rotate(token) }
	}

	@Test
	fun `logout revokes the family of the token`() {
		val issued = service.issue(user)
		val saved = stored.values.single()
		whenever(repository.findByTokenHash(saved.tokenHash)).thenReturn(Optional.of(saved))

		service.revokeFamily(issued.value)

		verify(repository).revokeFamily(eq(saved.familyId), any())
	}

	@Test
	fun `tokens are random and url safe`() {
		val values = (1..20).map { service.issue(user).value }

		assertEquals(20, values.toSet().size)
		values.forEach { assertNotNull(Regex("^[A-Za-z0-9_-]{43}$").matchEntire(it), it) }
	}
}

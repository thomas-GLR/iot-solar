package org.exemple.iotsolarapi.authentication

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.io.Decoders
import io.jsonwebtoken.security.Keys
import org.exemple.iotsolarapi.authentication.config.JwtProperties
import org.exemple.iotsolarapi.authentication.service.JwtService
import org.exemple.iotsolarapi.users.dao.model.User
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.util.Base64
import java.util.Date
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class JwtServiceTest {

	private val clock = MutableClock()
	private val properties = JwtProperties(secretKey = TEST_SECRET)
	private val jwtService = JwtService(properties, clock)
	private val user = User(id = 1, username = "alice", password = "hash", tokenVersion = 3)

	@Test
	fun `an access token round-trips with its claims`() {
		val claims = assertNotNull(jwtService.parseAccessToken(jwtService.generateAccessToken(user)))

		assertEquals("alice", claims.username)
		assertEquals(3, claims.tokenVersion)
		assertEquals(clock.now.plus(Duration.ofMinutes(15)), claims.expiresAt)
	}

	@Test
	fun `every access token has its own id`() {
		val first = jwtService.parseAccessToken(jwtService.generateAccessToken(user))!!
		val second = jwtService.parseAccessToken(jwtService.generateAccessToken(user))!!

		assert(first.tokenId != second.tokenId)
	}

	@Test
	fun `an expired access token is refused, after the 30 s clock skew`() {
		val token = jwtService.generateAccessToken(user)

		clock.advance(Duration.ofMinutes(15).plusSeconds(20))
		assertNotNull(jwtService.parseAccessToken(token))

		clock.advance(Duration.ofSeconds(20))
		assertNull(jwtService.parseAccessToken(token))
	}

	@Test
	fun `a token without the access type is refused`() {
		val token = signedToken { it }

		assertNull(jwtService.parseAccessToken(token))
	}

	@Test
	fun `a token for another audience is refused`() {
		val other = JwtService(properties.copy(audience = "another-app"), clock)

		assertNull(jwtService.parseAccessToken(other.generateAccessToken(user)))
	}

	@Test
	fun `a token from another issuer is refused`() {
		val other = JwtService(properties.copy(issuer = "another-api"), clock)

		assertNull(jwtService.parseAccessToken(other.generateAccessToken(user)))
	}

	@Test
	fun `a token signed with another key is refused`() {
		val otherKey = Base64.getEncoder().encodeToString(ByteArray(64) { 7 })
		val other = JwtService(properties.copy(secretKey = otherKey), clock)

		assertNull(jwtService.parseAccessToken(other.generateAccessToken(user)))
	}

	@Test
	fun `a tampered token is refused`() {
		val token = jwtService.generateAccessToken(user)
		val parts = token.split(".")
		val forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
			String(Base64.getUrlDecoder().decode(parts[1])).replace("alice", "admin").toByteArray()
		)

		assertNull(jwtService.parseAccessToken("${parts[0]}.$forgedPayload.${parts[2]}"))
	}

	@Test
	fun `an unsigned token (alg none) is refused`() {
		val unsigned = Jwts.builder()
			.issuer(properties.issuer)
			.audience().add(properties.audience).and()
			.subject("admin")
			.claim("typ", "access")
			.claim("ver", 0)
			.expiration(Date.from(clock.now.plusSeconds(600)))
			.compact()

		assertNull(jwtService.parseAccessToken(unsigned))
	}

	@Test
	fun `garbage is refused without exception`() {
		assertNull(jwtService.parseAccessToken("not-a-jwt"))
		assertNull(jwtService.parseAccessToken(""))
	}

	@Test
	fun `a key shorter than 256 bits stops the startup`() {
		val shortKey = Base64.getEncoder().encodeToString(ByteArray(16) { 1 })

		assertThrows<IllegalStateException> { JwtService(properties.copy(secretKey = shortKey), clock) }
	}

	@Test
	fun `an empty key stops the startup`() {
		assertThrows<IllegalStateException> { JwtService(properties.copy(secretKey = ""), clock) }
	}

	/** A token signed with the right key, issuer and audience, built by [customize]. */
	private fun signedToken(customize: (io.jsonwebtoken.JwtBuilder) -> io.jsonwebtoken.JwtBuilder): String {
		val key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET))
		val builder = Jwts.builder()
			.id("id")
			.issuer(properties.issuer)
			.audience().add(properties.audience).and()
			.subject("alice")
			.claim("ver", 3)
			.issuedAt(Date.from(clock.now))
			.expiration(Date.from(clock.now.plusSeconds(600)))
		return customize(builder).signWith(key, Jwts.SIG.HS256).compact()
	}
}

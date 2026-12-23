package org.exemple.iotsolarapi.authentication

import org.exemple.iotsolarapi.authentication.config.JwtProperties
import org.exemple.iotsolarapi.authentication.config.TokenConfiguration
import org.exemple.iotsolarapi.authentication.interfaces.AuthController
import org.exemple.iotsolarapi.authentication.service.AuthService
import org.exemple.iotsolarapi.authentication.service.JwtService
import org.exemple.iotsolarapi.exception.InvalidTokenException
import org.exemple.iotsolarapi.exception.TooManyRequestsException
import org.exemple.iotsolarapi.roles.dao.model.Role
import org.exemple.iotsolarapi.roles.dao.model.RoleName
import org.exemple.iotsolarapi.security.JsonAccessDeniedHandler
import org.exemple.iotsolarapi.security.JsonAuthenticationEntryPoint
import org.exemple.iotsolarapi.security.SpringSecurity
import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureStream
import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureStreamController
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.exemple.iotsolarapi.users.interfaces.UserController
import org.exemple.iotsolarapi.users.service.IotSolarUserDetailsService
import org.exemple.iotsolarapi.users.service.UserService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional

/**
 * The real security chain, filter, entry point and exception handler, with the services mocked.
 */
@WebMvcTest(controllers = [AuthController::class, UserController::class, TemperatureStreamController::class])
@Import(
	SpringSecurity::class,
	JsonAuthenticationEntryPoint::class,
	JsonAccessDeniedHandler::class,
	IotSolarUserDetailsService::class,
	JwtService::class,
	TokenConfiguration::class
)
@TestPropertySource(properties = ["security.jwt.secret-key=$TEST_SECRET"])
class SecurityWebTest {

	@Autowired
	private lateinit var mockMvc: MockMvc

	@Autowired
	private lateinit var jwtService: JwtService

	@Autowired
	private lateinit var properties: JwtProperties

	@MockitoBean
	private lateinit var userRepository: UserRepository

	@MockitoBean
	private lateinit var authService: AuthService

	@MockitoBean
	private lateinit var userService: UserService

	@MockitoBean
	private lateinit var temperatureStream: TemperatureStream

	private val alice = User(id = 1, username = "alice", password = "hash", roles = mutableSetOf(Role(RoleName.ROLE_USER)))
	private val newcomer = User(id = 2, username = "newcomer", password = "hash", roles = mutableSetOf(Role(RoleName.ROLE_NEW)))

	@BeforeEach
	fun users() {
		whenever(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice))
		whenever(userRepository.findByUsername("newcomer")).thenReturn(Optional.of(newcomer))
	}

	@Test
	fun `a valid access token authenticates the request`() {
		mockMvc.get("/users/me") { bearer(jwtService.generateAccessToken(alice)) }
			.andExpect {
				status { isOk() }
				jsonPath("$.username") { value("alice") }
				jsonPath("$.roles[0]") { value("ROLE_USER") }
			}
	}

	@Test
	fun `no token gives 401, not 403`() {
		mockMvc.get("/users/me").andExpectUnauthorized("Bearer")
	}

	@Test
	fun `an invalid token gives 401 invalid_token`() {
		mockMvc.get("/users/me") { bearer("garbage") }.andExpectUnauthorized("Bearer error=\"invalid_token\"")
	}

	@Test
	fun `an expired token gives 401 invalid_token`() {
		val past = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC)
		val expired = JwtService(properties, past).generateAccessToken(alice)

		mockMvc.get("/users/me") { bearer(expired) }.andExpectUnauthorized("Bearer error=\"invalid_token\"")
	}

	@Test
	fun `a revoked token (older token version) gives 401`() {
		val token = jwtService.generateAccessToken(alice)
		alice.bumpTokenVersion()

		mockMvc.get("/users/me") { bearer(token) }.andExpectUnauthorized("Bearer error=\"invalid_token\"")
	}

	@Test
	fun `a token of a deleted user gives 401`() {
		val token = jwtService.generateAccessToken(alice)
		whenever(userRepository.findByUsername("alice")).thenReturn(Optional.empty())

		mockMvc.get("/users/me") { bearer(token) }.andExpectUnauthorized("Bearer error=\"invalid_token\"")
	}

	@Test
	fun `a user without the role gets 403 JSON`() {
		mockMvc.get("/temperatures/stream") { bearer(jwtService.generateAccessToken(newcomer)) }
			.andExpect {
				status { isForbidden() }
				header { doesNotExist(HttpHeaders.WWW_AUTHENTICATE) }
				jsonPath("$.status") { value(403) }
			}
	}

	@Test
	fun `logout-all needs an access token`() {
		mockMvc.post("/auth/logout-all").andExpectUnauthorized("Bearer")
	}

	@Test
	fun `login is public, even with an expired token in the header`() {
		mockMvc.post("/auth/login") {
			bearer("expired-or-garbage")
			contentType = MediaType.APPLICATION_JSON
			content = """{"username":"alice","password":"secret"}"""
		}.andExpect { status { isOk() } }
	}

	@Test
	fun `a refused refresh token gives 401, not 500`() {
		whenever(authService.refresh(any(), any())).thenThrow(InvalidTokenException("reused"))

		mockMvc.post("/auth/refresh") {
			contentType = MediaType.APPLICATION_JSON
			content = """{"refreshToken":"abc"}"""
		}.andExpectUnauthorized("Bearer error=\"invalid_token\"")
	}

	@Test
	fun `a refresh token sent as a bare JSON string gives 400`() {
		mockMvc.post("/auth/refresh") {
			contentType = MediaType.APPLICATION_JSON
			content = "\"abc\""
		}.andExpect { status { isBadRequest() } }
	}

	@Test
	fun `a throttled login gives 429 with Retry-After`() {
		whenever(authService.login(any(), any(), any())).thenThrow(TooManyRequestsException(Duration.ofSeconds(90)))

		mockMvc.post("/auth/login") {
			contentType = MediaType.APPLICATION_JSON
			content = """{"username":"alice","password":"wrong"}"""
		}.andExpect {
			status { isTooManyRequests() }
			header { string(HttpHeaders.RETRY_AFTER, "90") }
		}
	}

	@Test
	fun `an empty password is refused at register`() {
		mockMvc.post("/auth/register") {
			contentType = MediaType.APPLICATION_JSON
			content = """{"username":"bob","password":""}"""
		}.andExpect { status { isBadRequest() } }
	}

	@Test
	fun `a one character password is accepted at register`() {
		mockMvc.post("/auth/register") {
			contentType = MediaType.APPLICATION_JSON
			content = """{"username":"bob","password":"x"}"""
		}.andExpect { status { isCreated() } }
	}

	private fun org.springframework.test.web.servlet.MockHttpServletRequestDsl.bearer(token: String) {
		header(HttpHeaders.AUTHORIZATION, "Bearer $token")
	}

	private fun ResultActionsDsl.andExpectUnauthorized(wwwAuthenticate: String) = andExpect {
		status { isUnauthorized() }
		header { string(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate) }
		jsonPath("$.status") { value(401) }
	}
}

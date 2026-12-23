package org.exemple.iotsolarapi.authentication.service

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.exemple.iotsolarapi.security.AccessTokenAuthentication
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.exemple.iotsolarapi.users.service.IotSolarUserDetailsService
import org.springframework.http.HttpHeaders
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Authenticates the requests that carry `Authorization: Bearer <access token>`.
 *
 * An invalid token never ends the request here: the request goes on unauthenticated, and Spring Security
 * answers 401 if the endpoint needs authentication (see `JsonAuthenticationEntryPoint`).
 */
@Component
class JwtAuthenticationFilter(
	private val jwtService: JwtService,
	private val userRepository: UserRepository,
	private val userDetailsService: IotSolarUserDetailsService
) : OncePerRequestFilter() {

	override fun doFilterInternal(
		request: HttpServletRequest,
		response: HttpServletResponse,
		filterChain: FilterChain
	) {
		val token = bearerToken(request)

		if (token != null && SecurityContextHolder.getContext().authentication == null) {
			authenticate(token, request)
		}

		filterChain.doFilter(request, response)
	}

	private fun authenticate(token: String, request: HttpServletRequest) {
		val claims = jwtService.parseAccessToken(token)
		if (claims == null) {
			logger.debug("Invalid or expired access token")
			return
		}

		val user = userRepository.findByUsername(claims.username).orElse(null)
		if (user == null) {
			logger.debug("Access token of an unknown user")
			return
		}

		if (user.tokenVersion != claims.tokenVersion) {
			logger.debug("Access token revoked (token version changed)")
			return
		}

		val authentication = AccessTokenAuthentication(userDetailsService.toUserDetails(user), claims.expiresAt)
		authentication.details = WebAuthenticationDetailsSource().buildDetails(request)

		val context = SecurityContextHolder.createEmptyContext()
		context.authentication = authentication
		SecurityContextHolder.setContext(context)
	}

	private fun bearerToken(request: HttpServletRequest): String? {
		val header = request.getHeader(HttpHeaders.AUTHORIZATION) ?: return null
		if (!header.startsWith(BEARER_PREFIX, ignoreCase = true)) {
			return null
		}
		return header.substring(BEARER_PREFIX.length).trim().ifEmpty { null }
	}

	companion object {
		private const val BEARER_PREFIX = "Bearer "
	}
}

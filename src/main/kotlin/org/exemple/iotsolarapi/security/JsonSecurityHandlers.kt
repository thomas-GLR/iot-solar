package org.exemple.iotsolarapi.security

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.exemple.iotsolarapi.exception.ErrorResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.stereotype.Component

/**
 * 401 for every request that needs authentication and has no valid access token.
 *
 * The client refreshes its token on this status, and only on this one (RFC 6750, section 3).
 */
@Component
class JsonAuthenticationEntryPoint(private val objectMapper: ObjectMapper) : AuthenticationEntryPoint {

	override fun commence(
		request: HttpServletRequest,
		response: HttpServletResponse,
		authException: AuthenticationException
	) {
		val hasToken = request.getHeader(HttpHeaders.AUTHORIZATION) != null
		response.setHeader(
			HttpHeaders.WWW_AUTHENTICATE,
			if (hasToken) "Bearer error=\"invalid_token\"" else "Bearer"
		)
		writeError(
			objectMapper, response, HttpStatus.UNAUTHORIZED,
			if (hasToken) "Jeton d'accès invalide ou expiré" else "Authentification requise"
		)
	}
}

/**
 * 403 for an authenticated user without the required role. Refreshing the token does not help.
 */
@Component
class JsonAccessDeniedHandler(private val objectMapper: ObjectMapper) : AccessDeniedHandler {

	override fun handle(
		request: HttpServletRequest,
		response: HttpServletResponse,
		accessDeniedException: AccessDeniedException
	) {
		writeError(objectMapper, response, HttpStatus.FORBIDDEN, "Vous n'avez pas les droits nécessaires")
	}
}

private fun writeError(objectMapper: ObjectMapper, response: HttpServletResponse, status: HttpStatus, message: String) {
	if (response.isCommitted) {
		return
	}
	response.status = status.value()
	response.contentType = MediaType.APPLICATION_JSON_VALUE
	response.characterEncoding = Charsets.UTF_8.name()
	objectMapper.writeValue(response.outputStream, ErrorResponse(status.value(), status.reasonPhrase, message))
}

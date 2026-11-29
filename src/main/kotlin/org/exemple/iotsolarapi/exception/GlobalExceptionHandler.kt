package org.exemple.iotsolarapi.exception

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

data class ErrorResponse(
	val status: Int,
	val error: String,
	val message: String?
)

@RestControllerAdvice
class GlobalExceptionHandler {

	private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

	@ExceptionHandler(MissingServletRequestParameterException::class, MethodArgumentTypeMismatchException::class)
	fun handleInvalidParameter(ex: Exception): ResponseEntity<ErrorResponse> =
		ResponseEntity.badRequest().body(ErrorResponse(400, "Bad Request", ex.message))

	@ExceptionHandler(BadCredentialsException::class)
	fun handleBadCredentials(ex: BadCredentialsException): ResponseEntity<ErrorResponse> {
		logger.error("Bad credentials: ${ex.message}")
		return ResponseEntity
			.status(HttpStatus.UNAUTHORIZED)
			.body(
				ErrorResponse(
					status = HttpStatus.UNAUTHORIZED.value(),
					error = "Unauthorized",
					message = "Identifiants incorrects"
				)
			)
	}

	@ExceptionHandler(UsernameNotFoundException::class)
	fun handleUserNotFound(ex: UsernameNotFoundException): ResponseEntity<ErrorResponse> {
		logger.error("User not found: ${ex.message}")
		return ResponseEntity
			.status(HttpStatus.UNAUTHORIZED)
			.body(
				ErrorResponse(
					status = HttpStatus.UNAUTHORIZED.value(),
					error = "Unauthorized",
					message = "Utilisateur non trouvé"
				)
			)
	}

	@ExceptionHandler(AuthorizationDeniedException::class)
	fun handleAccessDenied(e: AuthorizationDeniedException): ResponseEntity<Any> {
		return ResponseEntity
			.status(HttpStatus.FORBIDDEN)
			.body(
				ErrorResponse(
					status = HttpStatus.FORBIDDEN.value(),
					error = "Forbidden",
					message = "Vous n'avez pas les droits nécessaires"
				)
			)
	}

	@ExceptionHandler(Exception::class)
	fun handleGenericException(ex: Exception): ResponseEntity<ErrorResponse> {
		logger.error("Unexpected error: ${ex.message}", ex)
		return ResponseEntity
			.status(HttpStatus.INTERNAL_SERVER_ERROR)
			.body(
				ErrorResponse(
					status = HttpStatus.INTERNAL_SERVER_ERROR.value(),
					error = "Internal Server Error",
					message = ex.message
				)
			)
	}
}

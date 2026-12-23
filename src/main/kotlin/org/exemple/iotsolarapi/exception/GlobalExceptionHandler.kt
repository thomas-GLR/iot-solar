package org.exemple.iotsolarapi.exception

import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.server.ResponseStatusException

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
		error(HttpStatus.BAD_REQUEST, ex.message)

	@ExceptionHandler(MethodArgumentNotValidException::class)
	fun handleInvalidBody(ex: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> {
		val message = ex.bindingResult.fieldErrors.joinToString("; ") { "${it.field} : ${it.defaultMessage}" }
		return error(HttpStatus.BAD_REQUEST, message)
	}

	@ExceptionHandler(HttpMessageNotReadableException::class)
	fun handleUnreadableBody(ex: HttpMessageNotReadableException): ResponseEntity<ErrorResponse> =
		error(HttpStatus.BAD_REQUEST, "Corps de la requête invalide")

	/**
	 * Bad credentials, unknown user, locked account: always the same answer, so nobody can tell which users exist.
	 */
	@ExceptionHandler(AuthenticationException::class)
	fun handleAuthentication(ex: AuthenticationException): ResponseEntity<ErrorResponse> {
		logger.info("Authentication failed: {}", ex.javaClass.simpleName)
		return error(HttpStatus.UNAUTHORIZED, "Identifiants incorrects")
	}

	@ExceptionHandler(InvalidTokenException::class)
	fun handleInvalidToken(ex: InvalidTokenException): ResponseEntity<ErrorResponse> {
		logger.info("Refresh refused: {}", ex.message)
		return ResponseEntity
			.status(HttpStatus.UNAUTHORIZED)
			.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"")
			.body(body(HttpStatus.UNAUTHORIZED, "Session expirée, veuillez vous reconnecter"))
	}

	@ExceptionHandler(TooManyRequestsException::class)
	fun handleTooManyRequests(ex: TooManyRequestsException): ResponseEntity<ErrorResponse> =
		ResponseEntity
			.status(HttpStatus.TOO_MANY_REQUESTS)
			.header(HttpHeaders.RETRY_AFTER, ex.retryAfter.seconds.toString())
			.body(body(HttpStatus.TOO_MANY_REQUESTS, "Trop de tentatives, réessayez plus tard"))

	@ExceptionHandler(AuthorizationDeniedException::class)
	fun handleAccessDenied(e: AuthorizationDeniedException): ResponseEntity<ErrorResponse> =
		error(HttpStatus.FORBIDDEN, "Vous n'avez pas les droits nécessaires")

	@ExceptionHandler(ResponseStatusException::class)
	fun handleResponseStatus(ex: ResponseStatusException): ResponseEntity<ErrorResponse> {
		val status = HttpStatus.resolve(ex.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR
		return error(status, ex.reason)
	}

	/**
	 * Business errors: their messages are written for the user.
	 */
	@ExceptionHandler(IotSolarException::class)
	fun handleIotSolarException(ex: IotSolarException): ResponseEntity<ErrorResponse> {
		logger.error("Business error: ${ex.message}", ex)
		return error(HttpStatus.INTERNAL_SERVER_ERROR, ex.message)
	}

	/**
	 * Unexpected error: the details go to the logs, never to the client.
	 * Spring MVC errors (404, 405, 415...) keep their status and their standard detail.
	 */
	@ExceptionHandler(Exception::class)
	fun handleGenericException(ex: Exception): ResponseEntity<ErrorResponse> {
		if (ex is org.springframework.web.ErrorResponse) {
			val status = HttpStatus.resolve(ex.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR
			if (status.is4xxClientError) {
				return error(status, ex.body.detail)
			}
		}

		logger.error("Unexpected error: ${ex.message}", ex)
		return error(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du serveur")
	}

	private fun error(status: HttpStatus, message: String?): ResponseEntity<ErrorResponse> =
		ResponseEntity.status(status).body(body(status, message))

	private fun body(status: HttpStatus, message: String?) = ErrorResponse(status.value(), status.reasonPhrase, message)
}

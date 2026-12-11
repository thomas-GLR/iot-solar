package org.exemple.iotsolarapi.authentication.service

import org.exemple.iotsolarapi.exception.TooManyRequestsException
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration

/**
 * Brute-force protection of the authentication endpoints.
 *
 * - Failed logins are counted per (username, IP) pair: guessing one password is slowed down,
 *   but nobody can lock another user out from elsewhere.
 * - Failed logins are also counted per IP, with a higher limit, to slow down guessing many usernames.
 * - Register and refresh are limited per IP.
 */
@Service
class AuthRateLimiter(clock: Clock) {

	private val failedLoginsPerUserAndIp = AttemptLimiter(MAX_FAILED_LOGINS_PER_USER, LOGIN_WINDOW, clock)
	private val failedLoginsPerIp = AttemptLimiter(MAX_FAILED_LOGINS_PER_IP, LOGIN_WINDOW, clock)
	private val requestsPerIp = AttemptLimiter(MAX_REQUESTS_PER_IP, REQUEST_WINDOW, clock)
	private val failedPasswordChecksPerUser = AttemptLimiter(MAX_FAILED_LOGINS_PER_USER, LOGIN_WINDOW, clock)

	/**
	 * @throws TooManyRequestsException if this client must wait before trying to log in again.
	 */
	fun checkLogin(username: String, ip: String) {
		val retryAfter = listOfNotNull(
			failedLoginsPerUserAndIp.retryAfter(userKey(username, ip)),
			failedLoginsPerIp.retryAfter(ip)
		).maxOrNull()

		if (retryAfter != null) {
			throw TooManyRequestsException(retryAfter)
		}
	}

	fun loginFailed(username: String, ip: String) {
		failedLoginsPerUserAndIp.record(userKey(username, ip))
		failedLoginsPerIp.record(ip)
	}

	fun loginSucceeded(username: String, ip: String) {
		failedLoginsPerUserAndIp.reset(userKey(username, ip))
	}

	/**
	 * The current password checked on a password change: a stolen access token must not allow guessing it.
	 *
	 * @throws TooManyRequestsException if this user failed too many times.
	 */
	fun checkPasswordChange(username: String) {
		failedPasswordChecksPerUser.retryAfter(username.lowercase())?.let { throw TooManyRequestsException(it) }
	}

	fun passwordChangeFailed(username: String) {
		failedPasswordChecksPerUser.record(username.lowercase())
	}

	fun passwordChangeSucceeded(username: String) {
		failedPasswordChecksPerUser.reset(username.lowercase())
	}

	/**
	 * Count one call to register or refresh.
	 *
	 * @throws TooManyRequestsException if this IP made too many calls in the last minute.
	 */
	fun checkRequest(endpoint: String, ip: String) {
		val key = "$endpoint|$ip"
		requestsPerIp.retryAfter(key)?.let { throw TooManyRequestsException(it) }
		requestsPerIp.record(key)
	}

	@Scheduled(fixedRate = 600_000)
	fun purge() {
		failedLoginsPerUserAndIp.purge()
		failedLoginsPerIp.purge()
		requestsPerIp.purge()
		failedPasswordChecksPerUser.purge()
	}

	private fun userKey(username: String, ip: String) = "${username.lowercase()}|$ip"

	companion object {
		const val MAX_FAILED_LOGINS_PER_USER = 5
		const val MAX_FAILED_LOGINS_PER_IP = 20
		const val MAX_REQUESTS_PER_IP = 20
		val LOGIN_WINDOW: Duration = Duration.ofMinutes(15)
		val REQUEST_WINDOW: Duration = Duration.ofMinutes(1)
	}
}

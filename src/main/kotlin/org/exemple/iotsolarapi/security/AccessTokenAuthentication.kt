package org.exemple.iotsolarapi.security

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UserDetails
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * A request authenticated by an access token. Keeps the token expiry, so long-lived responses (SSE)
 * can be closed when the token expires.
 */
class AccessTokenAuthentication(
	principal: UserDetails,
	val expiresAt: Instant
) : UsernamePasswordAuthenticationToken(principal, null, principal.authorities) {

	companion object {
		/**
		 * @return how long the access token of the current request is still valid, or `null` if the
		 * request was not authenticated by an access token.
		 */
		fun remainingLifetime(clock: Clock = Clock.systemUTC()): Duration? {
			val authentication = SecurityContextHolder.getContext().authentication as? AccessTokenAuthentication
				?: return null
			return Duration.between(clock.instant(), authentication.expiresAt)
		}
	}
}

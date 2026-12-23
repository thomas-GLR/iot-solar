package org.exemple.iotsolarapi.exception

import java.time.Duration

/**
 * The refresh token is unknown, expired, revoked or already used: the client must log in again.
 * Mapped to HTTP 401. The message is for the logs only, never sent to the client.
 */
class InvalidTokenException(message: String) : RuntimeException(message)

/**
 * Too many attempts from this client. Mapped to HTTP 429 with a `Retry-After` header.
 */
class TooManyRequestsException(val retryAfter: Duration) : RuntimeException("Too many requests")

package org.exemple.iotsolarapi.authentication.service

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Counts attempts per key in a fixed window, in memory.
 *
 * Enough for a single instance of the API. Behind several instances, use a shared store (Redis, database).
 *
 * @param maxAttempts number of attempts allowed in the window.
 * @param window length of the window, counted from the first attempt.
 */
class AttemptLimiter(
	private val maxAttempts: Int,
	private val window: Duration,
	private val clock: Clock
) {
	private data class Window(val start: Instant, val count: Int)

	private val windows = ConcurrentHashMap<String, Window>()

	/**
	 * @return how long to wait before the next attempt, or `null` if the key may try now.
	 */
	fun retryAfter(key: String): Duration? {
		val now = clock.instant()
		val current = windows[key] ?: return null
		val end = current.start.plus(window)

		if (!now.isBefore(end) || current.count < maxAttempts) {
			return null
		}

		return Duration.between(now, end).coerceAtLeast(Duration.ofSeconds(1))
	}

	fun record(key: String) {
		val now = clock.instant()
		windows.compute(key) { _, current ->
			if (current == null || !now.isBefore(current.start.plus(window))) {
				Window(now, 1)
			} else {
				current.copy(count = current.count + 1)
			}
		}
	}

	fun reset(key: String) {
		windows.remove(key)
	}

	/**
	 * Forget the windows that have ended, so the map does not grow without limit.
	 */
	fun purge() {
		val now = clock.instant()
		windows.entries.removeIf { !now.isBefore(it.value.start.plus(window)) }
	}
}

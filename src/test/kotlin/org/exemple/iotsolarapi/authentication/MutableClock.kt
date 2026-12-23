package org.exemple.iotsolarapi.authentication

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * A clock the tests move forward by hand.
 */
class MutableClock(var now: Instant = Instant.parse("2026-01-01T10:00:00Z")) : Clock() {
	override fun getZone(): ZoneId = ZoneOffset.UTC
	override fun withZone(zone: ZoneId?): Clock = this
	override fun instant(): Instant = now

	fun advance(duration: Duration) {
		now = now.plus(duration)
	}
}

/** Test key (61 bytes), base64. */
const val TEST_SECRET = "c2VjcmV0LWtleS1mb3ItdGVzdHMtb25seS1ub3QtZm9yLXByb2R1Y3Rpb24tMDEyMzQ1Njc4OWFiY2RlZg=="

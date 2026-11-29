package org.exemple.iotsolarapi

import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDevice
import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import org.exemple.iotsolarapi.temperatures.dao.model.Temperature
import org.exemple.iotsolarapi.temperatures.dao.repository.TemperatureRepository
import org.exemple.iotsolarapi.temperatures.service.ScheduledTemperatures
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.LocalDate
import kotlin.test.assertEquals
import org.mockito.kotlin.*

class ScheduledTemperaturesTest {
	private val repository = mock<TemperatureRepository>()
	private val scheduled = ScheduledTemperatures(repository)

	private val midnight = LocalDateTime.of(2026, 11, 29, 0, 0)
	private val dayStart = midnight.minusDays(1)
	private val lastHour = dayStart.plusHours(23)

	private val top = ReadingDevice(1, ReadingDeviceName.TOP)
	private val bottom = ReadingDevice(2, ReadingDeviceName.BOTTOM)

	@Test
	fun `manual range includes end date through midnight of following day`() {
		val start = LocalDate.of(2026, 11, 27)
		val end = start.plusDays(1)
		val late = reading(4, 12.0, end.atTime(23, 59), top)
		val early = reading(5, 18.0, end.atTime(23, 1), top)
		whenever(repository.findByCollectionDateGreaterThanEqualAndCollectionDateLessThan(start.atStartOfDay(), end.plusDays(1).atStartOfDay()))
			.thenReturn(listOf(late, early))
		scheduled.aggregateDates(start, end)
		val saved = argumentCaptor<Iterable<Temperature>>()
		verify(repository).saveAll(saved.capture())
		assertEquals(15.0, saved.firstValue.single().value)
		assertEquals(end.atTime(23, 0), saved.firstValue.single().collectionDate)
	}

	@Test
	fun `midnight aggregates previous day per device and hour`() {
		val topEarly = reading(1, 10.0, lastHour.plusMinutes(5), top)
		val topLate = reading(2, 20.0, lastHour.plusMinutes(55), top)
		val bottomOnly = reading(3, 30.0, lastHour.plusMinutes(10), bottom)
		givenReadings(topEarly, topLate, bottomOnly)

		scheduled.aggregateCompletedHours(midnight)

		val saved = argumentCaptor<Iterable<Temperature>>()
		verify(repository).saveAll(saved.capture())
		val aggregate = saved.firstValue.single()
		assertEquals(15.0, aggregate.value)
		assertEquals(lastHour, aggregate.collectionDate)
		verify(repository).deleteAll(listOf(topEarly, topLate))
	}

	private fun givenReadings(vararg readings: Temperature) {
		whenever(
			repository.findByCollectionDateGreaterThanEqualAndCollectionDateLessThan(dayStart, midnight)
		).thenReturn(readings.toList())
	}

	private fun reading(id: Long, value: Double, at: LocalDateTime, device: ReadingDevice) =
		Temperature(id, value, at, device)
}

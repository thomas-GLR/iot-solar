package org.exemple.iotsolarapi.temperatures.service

import jakarta.transaction.Transactional
import org.exemple.iotsolarapi.temperatures.dao.model.Temperature
import org.exemple.iotsolarapi.temperatures.dao.repository.TemperatureRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Component
class ScheduledTemperatures(private val temperatureRepository: TemperatureRepository) {
	private val log = LoggerFactory.getLogger(ScheduledTemperatures::class.java)

	@Scheduled(fixedRate = 60 * 60 * 1000)
	@Transactional
	fun aggregateTemperatures() = aggregateCompletedHours(LocalDateTime.now())

	internal fun aggregateCompletedHours(now: LocalDateTime) {
		val start = now.toLocalDate().minusDays(1).atStartOfDay()
		val end = now.truncatedTo(ChronoUnit.HOURS)
		aggregateRange(start, end)
	}

	@Transactional
	fun aggregateDates(startDate: LocalDate, endDate: LocalDate) {
		aggregateRange(startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay())
	}

	private fun aggregateRange(start: LocalDateTime, end: LocalDateTime) {
		val readings = temperatureRepository.findByCollectionDateGreaterThanEqualAndCollectionDateLessThan(start, end)
		val groups = readings.groupBy { it.collectionDate.truncatedTo(ChronoUnit.HOURS) to it.readingDevice.id }
			.filterValues { it.size > 1 }
		val deleted = groups.values.flatten()
		val averages = groups.map { (key, values) ->
			Temperature(null, values.map { it.value }.average(), key.first, values.first().readingDevice)
		}
		log.info(
			"Aggregating temperatures from {} to {}: replacing {} readings with {} averages",
			start,
			end,
			deleted.size,
			averages.size
		)
		if (deleted.isNotEmpty()) {
			temperatureRepository.deleteAll(deleted)
			temperatureRepository.flush()
			temperatureRepository.saveAll(averages)
		}
	}
}

package org.exemple.iotsolarapi.temperatures.service

import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import java.time.LocalDateTime

/**
 * Published when a temperature is saved. Transactional listeners receive it after the commit.
 */
data class TemperatureCreated(
	val readingDeviceName: ReadingDeviceName,
	val value: Double,
	val collectionDate: LocalDateTime
)

package org.exemple.iotsolarapi.temperatures.interfaces

import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import org.exemple.iotsolarapi.temperatures.interfaces.dto.AggregationType
import org.exemple.iotsolarapi.temperatures.interfaces.dto.CreateTemperatureDto
import org.exemple.iotsolarapi.temperatures.interfaces.dto.TemperatureDto
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.exemple.iotsolarapi.temperatures.service.ScheduledTemperatures
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.time.LocalDateTime
import java.time.LocalDate

@PreAuthorize("hasAnyRole('ADMIN', 'USER')")
@RestController
@RequestMapping("/temperatures")
class TemperatureController(
	val temperatureService: TemperatureService,
	private val scheduledTemperatures: ScheduledTemperatures
) {

	@PreAuthorize("hasRole('ADMIN')")
	@PostMapping("/aggregate")
	fun aggregateTemperatures(
		@RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDate: LocalDate,
		@RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) endDate: LocalDate
	): ResponseEntity<Void> {
		if (startDate.isAfter(endDate) || endDate == LocalDate.MAX) {
			return ResponseEntity.badRequest().build()
		}
		scheduledTemperatures.aggregateDates(startDate, endDate)
		return ResponseEntity.noContent().build()
	}

	@GetMapping
	fun getAllTemperaturesForStartDateAndEndDate(
		@RequestParam("aggregation_type", required = false) aggregationType: AggregationType?,
		@RequestParam("start_date", required = false) startDate: LocalDateTime?,
		@RequestParam("end_date", required = false) endDate: LocalDateTime?
	): List<TemperatureDto> {
		return temperatureService.getAllTemperaturesForStartDateAndEndDate(aggregationType, startDate, endDate);
	}

	@GetMapping("/detail")
	fun getTemperaturesDetail(
		@RequestParam("first_date") firstDate: LocalDateTime,
		@RequestParam("end_date") endDate: LocalDateTime,
		@RequestParam("reading_device_name") readingDeviceName: ReadingDeviceName
	): List<TemperatureDto> {
		return temperatureService.getTemperaturesDetail(firstDate, endDate, readingDeviceName);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	fun createTemperature(@RequestBody createTemperatureDto: CreateTemperatureDto) {
		temperatureService.createTemperature(createTemperatureDto);
	}

	@GetMapping("/last-temperatures")
	fun getLastTemperatures(): List<TemperatureDto> {
		return temperatureService.getLastTemperatures()
	}
}

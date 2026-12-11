package org.exemple.iotsolarapi

import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import org.exemple.iotsolarapi.sse.SseBroadcaster
import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureStream
import org.exemple.iotsolarapi.temperatures.interfaces.dto.TemperatureDto
import org.exemple.iotsolarapi.temperatures.service.TemperatureCreated
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.core.task.SyncTaskExecutor
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder
import java.time.LocalDateTime

class TemperatureStreamTest {

	private val temperatureService = mock<TemperatureService>()
	private val emitter = mock<SseEmitter>()
	private val stream = TemperatureStream(
		temperatureService,
		SseBroadcaster(name = "test", executor = SyncTaskExecutor(), emitterFactory = { emitter })
	)

	private val event = TemperatureCreated(ReadingDeviceName.TOP, 21.5, LocalDateTime.of(2026, 12, 6, 10, 0))

	@Test
	fun `new temperature does not query the database without subscribers`() {
		stream.created(event)

		verify(temperatureService, never()).getLastTemperatures()
	}

	@Test
	fun `subscriber receives the latest temperatures on connect and after each new temperature`() {
		whenever(temperatureService.getLastTemperatures()).thenReturn(
			listOf(TemperatureDto(1, 21.5, event.collectionDate, ReadingDeviceName.TOP))
		)

		stream.subscribe()
		stream.created(event)

		verify(temperatureService, times(2)).getLastTemperatures()
		verify(emitter, times(2)).send(any<SseEventBuilder>())
	}
}

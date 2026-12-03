package org.exemple.iotsolarapi

import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureStream
import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureStreamController
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

class TemperatureStreamControllerTest {

	@Test
	fun `stream returns the emitter of a new subscription`() {
		val stream = mock<TemperatureStream>()
		val emitter = SseEmitter()
		whenever(stream.subscribe()).thenReturn(emitter)

		assertSame(emitter, TemperatureStreamController(stream).stream())
		verify(stream).subscribe()
	}
}

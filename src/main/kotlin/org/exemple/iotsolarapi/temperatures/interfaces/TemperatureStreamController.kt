package org.exemple.iotsolarapi.temperatures.interfaces

import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

@RestController
@RequestMapping("/temperatures")
@PreAuthorize("hasAnyRole('ADMIN', 'USER')")
class TemperatureStreamController(private val stream: TemperatureStream) {

	@GetMapping("/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
	fun stream(): SseEmitter = stream.subscribe()
}

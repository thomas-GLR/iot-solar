package org.exemple.iotsolarapi.temperatures.interfaces

import org.exemple.iotsolarapi.security.AccessTokenAuthentication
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
	/**
	 * The connection is closed when the access token expires: the client then refreshes it and reconnects.
	 */
	fun stream(): SseEmitter = stream.subscribe(AccessTokenAuthentication.remainingLifetime())
}

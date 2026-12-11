package org.exemple.iotsolarapi.temperatures.interfaces

import jakarta.annotation.PreDestroy
import org.exemple.iotsolarapi.sse.SseBroadcaster
import org.exemple.iotsolarapi.temperatures.service.TemperatureCreated
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.time.Duration

/**
 * Sends the latest temperatures to the SSE clients each time a temperature is saved.
 */
@Component
class TemperatureStream internal constructor(
	private val temperatureService: TemperatureService,
	private val broadcaster: SseBroadcaster
) {

	@Autowired
	constructor(temperatureService: TemperatureService) : this(temperatureService, SseBroadcaster(STREAM_NAME))

	private val logger: Logger = LoggerFactory.getLogger(TemperatureStream::class.java)

	/**
	 * Open a connection. The current latest temperatures are sent at once.
	 *
	 * @param maxTimeout the connection is closed after this time at most (remaining lifetime of the access token).
	 */
	fun subscribe(maxTimeout: Duration? = null): SseEmitter = broadcaster.subscribe(maxTimeout) {
		SseEmitter.event().name(LAST_TEMPERATURES_EVENT).data(temperatureService.getLastTemperatures())
	}

	/**
	 * Runs after the transaction that saved the temperature is committed.
	 */
	@TransactionalEventListener(fallbackExecution = true)
	fun created(event: TemperatureCreated) {
		if (!broadcaster.hasSubscribers()) {
			return
		}

		logger.debug("Diffusion des dernières températures après la mesure {}", event)
		broadcaster.broadcast(LAST_TEMPERATURES_EVENT) { temperatureService.getLastTemperatures() }
	}

	@Scheduled(fixedRate = 15_000)
	fun heartbeat() {
		broadcaster.heartbeat()
	}

	@PreDestroy
	fun shutdown() {
		broadcaster.shutdown()
	}

	companion object {
		const val LAST_TEMPERATURES_EVENT = "last-temperatures"
		private const val STREAM_NAME = "temperatures"
	}
}

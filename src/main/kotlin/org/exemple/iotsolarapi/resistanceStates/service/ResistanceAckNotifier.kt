package org.exemple.iotsolarapi.resistanceStates.service

import jakarta.annotation.PreDestroy
import org.exemple.iotsolarapi.resistanceStates.interfaces.dto.ResistanceStateDto
import org.exemple.iotsolarapi.sse.SseBroadcaster
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

/**
 * Sends the resistance acknowledgements received from the ESP32 to the SSE clients.
 */
@Service
class ResistanceAckNotifier {

	private val broadcaster = SseBroadcaster("resistance-ack")

	fun subscribe(): SseEmitter = broadcaster.subscribe()

	fun notify(event: ResistanceStateDto) {
		broadcaster.broadcast(RESISTANCE_ACK_EVENT) { event }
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
		private const val RESISTANCE_ACK_EVENT = "resistance-ack"
	}
}

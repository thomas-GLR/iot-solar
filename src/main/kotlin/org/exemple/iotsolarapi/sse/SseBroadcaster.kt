package org.exemple.iotsolarapi.sse

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.core.task.TaskExecutor
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor

/**
 * Keeps the open SSE connections of one stream and sends events to them.
 *
 * Every send runs on a single thread with a bounded queue: events reach each client in order,
 * and a slow client cannot make the pending work grow without limit.
 *
 * @param name the stream name, used for the thread name and the logs.
 * @param timeout how long a connection stays open before the client has to reconnect.
 */
class SseBroadcaster(
	private val name: String,
	private val timeout: Duration = DEFAULT_TIMEOUT,
	private val executor: TaskExecutor = boundedExecutor(name),
	private val emitterFactory: (Long) -> SseEmitter = { SseEmitter(it) }
) {

	private val logger: Logger = LoggerFactory.getLogger(SseBroadcaster::class.java)

	private val subscribers: MutableSet<SseEmitter> = ConcurrentHashMap.newKeySet()

	/**
	 * Open a new connection.
	 *
	 * @param maxTimeout optional upper bound of the connection time, e.g. the remaining lifetime of the
	 * client's access token: once it has expired the client must reconnect, and so prove it is still authorized.
	 * @param initialEvent optional event sent to this subscriber only, right after it connects.
	 * @return the emitter to return from the controller.
	 */
	fun subscribe(maxTimeout: Duration? = null, initialEvent: (() -> SseEventBuilder)? = null): SseEmitter {
		val emitter = emitterFactory(connectionTimeout(maxTimeout).toMillis())
		subscribers.add(emitter)
		emitter.onCompletion { subscribers.remove(emitter) }
		emitter.onTimeout {
			subscribers.remove(emitter)
			emitter.complete()
		}
		emitter.onError { subscribers.remove(emitter) }

		if (initialEvent != null) {
			runAsync { send(emitter, initialEvent()) }
		}

		return emitter
	}

	/**
	 * Send an event to every subscriber. The data is computed once, only when someone is connected.
	 *
	 * @param eventName the SSE event name.
	 * @param data supplies the event data.
	 */
	fun broadcast(eventName: String, data: () -> Any) {
		if (!hasSubscribers()) {
			return
		}

		runAsync {
			val payload = data()
			// An SseEventBuilder cannot be sent twice: build one per subscriber.
			subscribers.forEach { send(it, SseEmitter.event().name(eventName).data(payload)) }
		}
	}

	/**
	 * Send an SSE comment to keep idle connections open and detect closed ones.
	 */
	fun heartbeat() {
		if (!hasSubscribers()) {
			return
		}

		runAsync {
			subscribers.forEach { send(it, SseEmitter.event().comment(HEARTBEAT)) }
		}
	}

	fun hasSubscribers(): Boolean = subscribers.isNotEmpty()

	/**
	 * Close every connection and stop the sending thread.
	 */
	fun shutdown() {
		subscribers.forEach { it.complete() }
		subscribers.clear()
		(executor as? DisposableBean)?.destroy()
	}

	private fun connectionTimeout(maxTimeout: Duration?): Duration {
		if (maxTimeout == null) {
			return timeout
		}
		return minOf(timeout, maxTimeout).coerceAtLeast(MIN_TIMEOUT)
	}

	private fun runAsync(task: () -> Unit) {
		executor.execute {
			try {
				task()
			} catch (e: Exception) {
				logger.error("Flux SSE {} : échec de l'envoi d'un événement", name, e)
			}
		}
	}

	private fun send(emitter: SseEmitter, event: SseEventBuilder) {
		try {
			emitter.send(event)
		} catch (e: Exception) {
			// The servlet container reports the failure itself: completeWithError must not be called here.
			subscribers.remove(emitter)
			logger.debug("Flux SSE {} : client déconnecté ({})", name, e.message)
		}
	}

	companion object {
		val DEFAULT_TIMEOUT: Duration = Duration.ofMinutes(10)
		private val MIN_TIMEOUT: Duration = Duration.ofSeconds(1)

		private const val HEARTBEAT = "heartbeat"
		private const val QUEUE_CAPACITY = 100

		private fun boundedExecutor(name: String): ThreadPoolTaskExecutor {
			val executor = ThreadPoolTaskExecutor()
			executor.setCorePoolSize(1)
			executor.setMaxPoolSize(1)
			executor.setQueueCapacity(QUEUE_CAPACITY)
			executor.setThreadNamePrefix("sse-$name-")
			executor.setRejectedExecutionHandler(ThreadPoolExecutor.DiscardOldestPolicy())
			executor.initialize()
			return executor
		}
	}
}

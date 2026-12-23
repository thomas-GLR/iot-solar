package org.exemple.iotsolarapi

import org.exemple.iotsolarapi.sse.SseBroadcaster
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.core.task.SyncTaskExecutor
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder
import java.io.IOException
import java.time.Duration
import java.util.function.Consumer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SseBroadcasterTest {

	private val emitters = ArrayDeque<SseEmitter>()
	private val timeouts = mutableListOf<Long>()

	private val broadcaster = SseBroadcaster(
		name = "test",
		executor = SyncTaskExecutor(),
		emitterFactory = { timeout ->
			timeouts.add(timeout)
			emitters.removeFirst()
		}
	)

	@Test
	fun `subscribe opens an emitter with a ten minute timeout`() {
		givenEmitters(1)

		broadcaster.subscribe()

		assertEquals(Duration.ofMinutes(10).toMillis(), timeouts.single())
		assertTrue(broadcaster.hasSubscribers())
	}

	@Test
	fun `the timeout is capped by the remaining lifetime of the access token`() {
		givenEmitters(3)

		broadcaster.subscribe(maxTimeout = Duration.ofMinutes(4))
		broadcaster.subscribe(maxTimeout = Duration.ofMinutes(30))
		broadcaster.subscribe(maxTimeout = Duration.ofSeconds(-5))

		assertEquals(
			listOf(Duration.ofMinutes(4), Duration.ofMinutes(10), Duration.ofSeconds(1)).map { it.toMillis() },
			timeouts
		)
	}

	@Test
	fun `completion removes the subscriber`() {
		val emitter = givenEmitters(1).single()
		broadcaster.subscribe()

		argumentCaptor<Runnable>().apply {
			verify(emitter).onCompletion(capture())
			firstValue.run()
		}

		assertFalse(broadcaster.hasSubscribers())
	}

	@Test
	fun `timeout removes and completes the subscriber`() {
		val emitter = givenEmitters(1).single()
		broadcaster.subscribe()

		argumentCaptor<Runnable>().apply {
			verify(emitter).onTimeout(capture())
			firstValue.run()
		}

		assertFalse(broadcaster.hasSubscribers())
		verify(emitter).complete()
	}

	@Test
	fun `error removes the subscriber`() {
		val emitter = givenEmitters(1).single()
		broadcaster.subscribe()

		argumentCaptor<Consumer<Throwable>>().apply {
			verify(emitter).onError(capture())
			firstValue.accept(IOException("closed"))
		}

		assertFalse(broadcaster.hasSubscribers())
	}

	@Test
	fun `initial event is sent to the new subscriber only`() {
		val (first, second) = givenEmitters(2)
		broadcaster.subscribe()

		broadcaster.subscribe { SseEmitter.event().name("initial").data("snapshot") }

		verify(first, never()).send(any<SseEventBuilder>())
		verify(second).send(any<SseEventBuilder>())
	}

	@Test
	fun `broadcast computes the data once and sends it to every subscriber`() {
		val (first, second) = givenEmitters(2)
		broadcaster.subscribe()
		broadcaster.subscribe()
		var calls = 0

		broadcaster.broadcast("event") { calls++ }

		assertEquals(1, calls)
		verify(first).send(any<SseEventBuilder>())
		verify(second).send(any<SseEventBuilder>())
	}

	@Test
	fun `failed send removes the subscriber without completing it with an error`() {
		val (broken, healthy) = givenEmitters(2)
		whenever(broken.send(any<SseEventBuilder>())).thenThrow(IOException("broken pipe"))
		broadcaster.subscribe()
		broadcaster.subscribe()

		broadcaster.broadcast("event") { "data" }
		broadcaster.heartbeat()

		verify(broken, times(1)).send(any<SseEventBuilder>())
		verify(broken, never()).completeWithError(any())
		verify(healthy, times(2)).send(any<SseEventBuilder>())
	}

	@Test
	fun `nothing is computed or sent without subscribers`() {
		var calls = 0

		broadcaster.broadcast("event") { calls++ }
		broadcaster.heartbeat()

		assertEquals(0, calls)
	}

	@Test
	fun `shutdown completes every subscriber`() {
		val (first, second) = givenEmitters(2)
		broadcaster.subscribe()
		broadcaster.subscribe()

		broadcaster.shutdown()

		verify(first).complete()
		verify(second).complete()
		assertFalse(broadcaster.hasSubscribers())
	}

	private fun givenEmitters(count: Int): List<SseEmitter> {
		val created = List(count) { mock<SseEmitter>() }
		emitters.addAll(created)
		return created
	}
}

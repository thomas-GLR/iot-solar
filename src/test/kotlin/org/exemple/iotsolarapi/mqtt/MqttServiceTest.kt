package org.exemple.iotsolarapi.mqtt

import org.eclipse.paho.client.mqttv3.IMqttClient
import org.eclipse.paho.client.mqttv3.IMqttMessageListener
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.exemple.iotsolarapi.config.MqttConfiguration
import org.exemple.iotsolarapi.mqtt.service.MqttService
import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import org.exemple.iotsolarapi.resistanceStates.service.ResistanceStateService
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.*
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MqttServiceTest {
	private val client = mock<IMqttClient> { on { isConnected } doReturn true }
	private val temperatures = mock<TemperatureService>()
	private val resistances = mock<ResistanceStateService>()
	private val service = MqttService(client, temperatures, resistances)

	private val topics = listOf(
		"iotsolar/temperature/top",
		"iotsolar/temperature/middle",
		"iotsolar/temperature/bottom",
		"iotsolar/resistance/ack"
	)

	@AfterEach
	fun stop() = service.stop()

	@Test
	fun `failed save does not reach the MQTT client and next message is saved`() {
		whenever(temperatures.createTemperature(71.76, ReadingDeviceName.TOP))
			.thenThrow(RuntimeException("database down"))
		service.start()
		val listener = listenerOf("iotsolar/temperature/top")

		listener.messageArrived("iotsolar/temperature/top", message("71.76"))
		listener.messageArrived("iotsolar/temperature/top", message("72.5"))

		verify(temperatures).createTemperature(72.5, ReadingDeviceName.TOP)
	}

	@Test
	fun `invalid value is ignored`() {
		service.start()

		listenerOf("iotsolar/temperature/bottom").messageArrived("iotsolar/temperature/bottom", message("abc"))

		verifyNoInteractions(temperatures)
	}

	@Test
	fun `failed resistance ack does not reach the MQTT client`() {
		whenever(resistances.updateResistanceStateFromEsp32Ack()).thenThrow(RuntimeException("database down"))
		service.start()

		listenerOf("iotsolar/resistance/ack").messageArrived("iotsolar/resistance/ack", message("1"))

		verify(resistances).updateResistanceStateFromEsp32Ack()
	}

	@Test
	fun `every topic is subscribed again after a reconnection`() {
		service.start()
		verify(client).setCallback(service)
		topics.forEach { listenerOf(it) }

		service.connectComplete(true, "tcp://localhost:1883")

		topics.forEach { verify(client, timeout(2000).times(2)).subscribe(eq(it), eq(1), any<IMqttMessageListener>()) }
	}

	@Test
	fun `failed subscription is retried while connected`() {
		doThrow(RuntimeException("timeout")).doNothing()
			.whenever(client).subscribe(eq("iotsolar/temperature/top"), eq(1), any<IMqttMessageListener>())

		service.start()

		verify(client, timeout(15_000).times(2))
			.subscribe(eq("iotsolar/temperature/top"), eq(1), any<IMqttMessageListener>())
	}

	@Test
	fun `connection options enable automatic reconnection`() {
		val options = MqttConfiguration.connectionOptions("user", "test")

		assertTrue(options.isAutomaticReconnect)
		assertEquals(30_000, options.maxReconnectDelay)
		assertEquals("user", options.userName)
		assertEquals("test", String(options.password))
	}

	private fun listenerOf(topic: String): IMqttMessageListener {
		val listener = argumentCaptor<IMqttMessageListener>()
		verify(client, timeout(2000)).subscribe(eq(topic), eq(1), listener.capture())
		return listener.lastValue
	}

	private fun message(value: String) = MqttMessage(value.toByteArray())
}

package org.exemple.iotsolarapi.mqtt.service

import jakarta.annotation.PreDestroy
import org.eclipse.paho.client.mqttv3.IMqttClient
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.exemple.iotsolarapi.exception.IotSolarException
import org.exemple.iotsolarapi.readingDevices.dao.model.ReadingDeviceName
import org.exemple.iotsolarapi.resistanceStates.service.ResistanceStateService
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Service
class MqttService(
	private val mqttClient: IMqttClient,
	private val temperatureService: TemperatureService,
	private val resistanceStateService: ResistanceStateService
) : MqttCallbackExtended {

	private val logger: Logger = LoggerFactory.getLogger(MqttService::class.java)

	private val TOPIC_TEMPERATURE_TOP = "iotsolar/temperature/top"
	private val TOPIC_TEMPERATURE_MIDDLE = "iotsolar/temperature/middle"
	private val TOPIC_TEMPERATURE_BOTTOM = "iotsolar/temperature/bottom"

	private val TOPIC_RESISTANCE_ACK = "iotsolar/resistance/ack"

	private val SUBSCRIPTION_RETRY_DELAY_SECONDS = 10L

	/**
	 * Subscribing blocks until the broker answers, which must never happen on the MQTT callback thread.
	 */
	private val subscriptionExecutor = Executors.newSingleThreadScheduledExecutor { task ->
		Thread(task, "mqtt-subscription").apply { isDaemon = true }
	}

	/**
	 * Subscribe to topics when the application is ready
	 */
	@EventListener(ApplicationReadyEvent::class)
	fun start() {
		mqttClient.setCallback(this)
		subscriptionExecutor.execute(::subscribeToTopics)
	}

	@PreDestroy
	fun stop() {
		subscriptionExecutor.shutdownNow()
	}

	override fun connectionLost(cause: Throwable?) {
		logger.warn("Connexion MQTT perdue, reconnexion automatique en cours", cause)
	}

	/**
	 * The session is clean, so the subscriptions are lost with the connection and must be made again.
	 */
	override fun connectComplete(reconnect: Boolean, serverURI: String?) {
		logger.info("Connexion MQTT rétablie avec {}", serverURI)
		subscriptionExecutor.execute(::subscribeToTopics)
	}

	// Messages are handled by the listener of each subscription
	override fun messageArrived(topic: String?, message: MqttMessage?) = Unit

	override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit

	private fun subscribeToTopics() {
		// When disconnected, connectComplete subscribes again after the reconnection
		if (!mqttClient.isConnected) return

		val subscriptions = listOf(
			subscribe(TOPIC_TEMPERATURE_TOP) { handleTopicTemperature(TOPIC_TEMPERATURE_TOP, it, ReadingDeviceName.TOP) },
			subscribe(TOPIC_TEMPERATURE_MIDDLE) { handleTopicTemperature(TOPIC_TEMPERATURE_MIDDLE, it, ReadingDeviceName.MIDDLE) },
			subscribe(TOPIC_TEMPERATURE_BOTTOM) { handleTopicTemperature(TOPIC_TEMPERATURE_BOTTOM, it, ReadingDeviceName.BOTTOM) },
			subscribe(TOPIC_RESISTANCE_ACK) { resistanceStateService.updateResistanceStateFromEsp32Ack() }
		)

		if (subscriptions.contains(false)) {
			subscriptionExecutor.schedule(::subscribeToTopics, SUBSCRIPTION_RETRY_DELAY_SECONDS, TimeUnit.SECONDS)
		}
	}

	/**
	 * @return true if the subscription succeeded.
	 */
	private fun subscribe(topic: String, handler: (MqttMessage) -> Unit): Boolean =
		try {
			logger.info("Souscription au topic: {}", topic)

			mqttClient.subscribe(topic, 1) { _, message ->
				logger.info("Message reçu sur {}: {}", topic, message)

				// Paho closes the connection when a listener throws: an error must only lose this message
				try {
					handler(message)
				} catch (e: Exception) {
					logger.error("Message ignoré, erreur lors du traitement du topic {}: {}", topic, e.message, e)
				}
			}
			true
		} catch (e: Exception) {
			logger.error("Erreur lors de la souscription au topic {}: {}", topic, e.message)
			false
		}

	fun handleTopicTemperature(topic: String, message: MqttMessage, readingDeviceName: ReadingDeviceName) {
		logger.info("Lecture du message: {} reçu sur le topic: {}", message, topic)

		val stringValue = String(message.payload, Charsets.UTF_8);

		val sensorValue =
			stringValue.toDoubleOrNull() ?: throw IotSolarException.sensorValueIsNotADoubleValue(stringValue)

		temperatureService.createTemperature(sensorValue, readingDeviceName)
		logger.info("Température créée avec succès depuis le topic: {}", topic)
	}
}

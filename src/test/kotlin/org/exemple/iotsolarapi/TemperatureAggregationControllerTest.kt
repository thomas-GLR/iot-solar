package org.exemple.iotsolarapi

import org.exemple.iotsolarapi.temperatures.interfaces.TemperatureController
import org.exemple.iotsolarapi.temperatures.service.ScheduledTemperatures
import org.exemple.iotsolarapi.temperatures.service.TemperatureService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.*
import org.springframework.http.HttpStatus
import java.time.LocalDate
import kotlin.test.assertEquals

class TemperatureAggregationControllerTest {
    private val aggregation = mock<ScheduledTemperatures>()
    private val controller = TemperatureController(mock<TemperatureService>(), aggregation)

    @Test
    fun `valid dates invoke aggregation`() {
        val date = LocalDate.of(2026, 11, 28)
        assertEquals(HttpStatus.NO_CONTENT, controller.aggregateTemperatures(date, date).statusCode)
        verify(aggregation).aggregateDates(date, date)
    }

    @Test
    fun `invalid range is rejected`() {
        val date = LocalDate.of(2026, 11, 28)
        assertEquals(HttpStatus.BAD_REQUEST, controller.aggregateTemperatures(date, date.minusDays(1)).statusCode)
        verifyNoInteractions(aggregation)
    }
}

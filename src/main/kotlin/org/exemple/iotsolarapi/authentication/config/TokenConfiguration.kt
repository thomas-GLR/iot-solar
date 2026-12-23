package org.exemple.iotsolarapi.authentication.config

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration
@EnableConfigurationProperties(JwtProperties::class)
class TokenConfiguration {

	/**
	 * Time source of the token code, replaced in the tests.
	 */
	@Bean
	fun clock(): Clock = Clock.systemUTC()
}

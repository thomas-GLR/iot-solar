package org.exemple.iotsolarapi.security

import jakarta.servlet.DispatcherType
import org.exemple.iotsolarapi.authentication.service.JwtAuthenticationFilter
import org.exemple.iotsolarapi.users.service.IotSolarUserDetailsService
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.AuthenticationProvider
import org.springframework.security.authentication.dao.DaoAuthenticationProvider
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SpringSecurity(
	private val jwtAuthenticationFilter: JwtAuthenticationFilter,
	private val iotSolarUserDetailsService: IotSolarUserDetailsService,
	private val authenticationEntryPoint: JsonAuthenticationEntryPoint,
	private val accessDeniedHandler: JsonAccessDeniedHandler
) {

	@Bean
	fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
		http
			// Stateless bearer-token API, no cookies: no CSRF exposure.
			.csrf { it.disable() }
			.formLogin { it.disable() }
			.httpBasic { it.disable() }
			.logout { it.disable() }
			.authorizeHttpRequests { auth ->
				auth
					.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
					.requestMatchers("/").permitAll()
					.requestMatchers("/actuator/health").permitAll()
					.requestMatchers(HttpMethod.POST, "/auth/logout-all").authenticated()
					.requestMatchers(
						HttpMethod.POST,
						"/auth/login", "/auth/register", "/auth/refresh", "/auth/logout"
					).permitAll()
					.requestMatchers("/admin/**").hasRole("ADMIN")
					.requestMatchers("/error").permitAll()
					.anyRequest().authenticated()
			}
			.exceptionHandling {
				it.authenticationEntryPoint(authenticationEntryPoint)
				it.accessDeniedHandler(accessDeniedHandler)
			}
			.sessionManagement { session ->
				session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
			}
			.authenticationProvider(authenticationProvider())
			.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)

		return http.build()
	}

	/**
	 * The JWT filter is a bean, so Spring Boot would also register it as a servlet filter:
	 * it must only run inside the security chain.
	 */
	@Bean
	fun jwtFilterRegistration(filter: JwtAuthenticationFilter): FilterRegistrationBean<JwtAuthenticationFilter> {
		val registration = FilterRegistrationBean(filter)
		registration.isEnabled = false
		return registration
	}

	@Bean
	fun authenticationProvider(): AuthenticationProvider {
		val authProvider = DaoAuthenticationProvider(iotSolarUserDetailsService)
		authProvider.setPasswordEncoder(passwordEncoder())
		return authProvider
	}

	@Bean
	fun authenticationManager(config: AuthenticationConfiguration): AuthenticationManager {
		return config.authenticationManager
	}

	@Bean
	fun passwordEncoder(): PasswordEncoder {
		return BCryptPasswordEncoder()
	}
}

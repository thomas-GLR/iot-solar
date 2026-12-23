package org.exemple.iotsolarapi.admin.service

import org.exemple.iotsolarapi.authentication.service.PasswordPolicy
import org.exemple.iotsolarapi.roles.dao.model.RoleName
import org.exemple.iotsolarapi.roles.dao.repository.RoleRepository
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.CommandLineRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.password.PasswordEncoder


@Configuration
class AdminSeeder(
	private val userRepository: UserRepository,
	private val roleRepository: RoleRepository,
) {
	@Value("\${security.admin.initial-password:}")
	private val adminInitialPassword: String = ""

	@Bean
	fun initAdmin(passwordEncoder: PasswordEncoder): CommandLineRunner {
		return CommandLineRunner {
			if (userRepository.findByUsername(ADMIN_USERNAME).isEmpty) {
				checkInitialPassword()

				val roleAdmin = roleRepository.findByName(RoleName.ROLE_ADMIN).orElseThrow {
					IllegalStateException("Role ${RoleName.ROLE_ADMIN.name} not found")
				}

				val admin = User(
					username = ADMIN_USERNAME,
					password = passwordEncoder.encode(adminInitialPassword),
					roles = mutableSetOf(roleAdmin)
				)

				userRepository.save(admin)
			}
		}
	}

	private fun checkInitialPassword() {
		check(adminInitialPassword.isNotEmpty()) {
			"No admin account yet: set ADMIN_INITIAL_PASSWORD to create it"
		}

		check(PasswordPolicy.fitsBcrypt(adminInitialPassword)) {
			"ADMIN_INITIAL_PASSWORD is longer than ${PasswordPolicy.MAX_BYTES} bytes"
		}
	}

	companion object {
		private const val ADMIN_USERNAME = "admin"
	}
}

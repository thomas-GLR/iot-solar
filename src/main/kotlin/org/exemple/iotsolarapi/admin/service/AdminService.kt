package org.exemple.iotsolarapi.admin.service

import org.exemple.iotsolarapi.admin.interfaces.PromoteUserDto
import org.exemple.iotsolarapi.authentication.service.PasswordPolicy
import org.exemple.iotsolarapi.authentication.service.SessionService
import org.exemple.iotsolarapi.roles.dao.repository.RoleRepository
import org.exemple.iotsolarapi.users.dao.model.User
import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class AdminService(
	private val userRepository: UserRepository,
	private val passwordEncoder: PasswordEncoder,
	private val roleRepository: RoleRepository,
	private val sessionService: SessionService
) {
	/**
	 * @return the temporary password, to give to the user.
	 */
	@Transactional
	fun resetPassword(id: Long): String {
		val user = findUser(id)
		val temporaryPassword = PasswordPolicy.temporaryPassword()

		user.setPassword(passwordEncoder.encode(temporaryPassword))
		sessionService.revokeAll(user)

		return temporaryPassword
	}

	@Transactional
	fun promote(id: Long, promoteUserDto: PromoteUserDto) {
		val user = findUser(id)

		val role = roleRepository.findByName(promoteUserDto.newRoleName).orElseThrow {
			ResponseStatusException(HttpStatus.BAD_REQUEST, "Le rôle ${promoteUserDto.newRoleName.name} n'existe pas")
		}

		user.addRole(role)
		userRepository.save(user)
	}

	/**
	 * Remove every role, and close all the user's sessions.
	 */
	@Transactional
	fun clearRoles(id: Long) {
		val user = findUser(id)
		user.clearRoles()
		sessionService.revokeAll(user)
	}

	private fun findUser(id: Long): User =
		userRepository.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable")
		}
}

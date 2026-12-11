package org.exemple.iotsolarapi.users.service

import org.exemple.iotsolarapi.users.dao.repository.UserRepository
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Service


@Service
class IotSolarUserDetailsService(
	val userRepository: UserRepository
) : UserDetailsService {

	override fun loadUserByUsername(username: String): UserDetails {
		val user = userRepository.findByUsername(username)
			.orElseThrow {
				UsernameNotFoundException("User not found")
			}

		return toUserDetails(user)
	}

	fun toUserDetails(user: org.exemple.iotsolarapi.users.dao.model.User): UserDetails =
		User(
			user.username,
			user.password,
			user.roles.map { role -> SimpleGrantedAuthority(role.name.name) }
		)
}

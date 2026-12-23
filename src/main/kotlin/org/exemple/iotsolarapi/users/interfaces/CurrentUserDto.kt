package org.exemple.iotsolarapi.users.interfaces

/**
 * The connected user. A user with only `ROLE_NEW` has not been accepted by an admin yet.
 */
data class CurrentUserDto(
	val username: String,
	val roles: List<String>
)

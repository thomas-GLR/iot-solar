package org.exemple.iotsolarapi.users.interfaces

import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

/**
 * The rules for the new password are checked by `PasswordPolicy`.
 */
data class ChangePasswordRequestDto(
	@field:NotEmpty
	@field:Size(max = 128)
	val currentPassword: String,

	@field:NotEmpty
	val newPassword: String
)

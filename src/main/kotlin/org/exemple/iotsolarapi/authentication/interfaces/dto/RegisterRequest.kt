package org.exemple.iotsolarapi.authentication.interfaces.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * The password rules are checked by `PasswordPolicy`.
 */
data class RegisterRequest(
	@field:NotBlank
	@field:Size(min = 3, max = 50)
	@field:Pattern(
		regexp = "^[A-Za-z0-9._-]+$",
		message = "ne peut contenir que des lettres, des chiffres, '.', '_' et '-'"
	)
	val username: String,

	@field:NotEmpty
	val password: String
)

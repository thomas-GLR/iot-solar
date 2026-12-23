package org.exemple.iotsolarapi.authentication.interfaces.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class LoginRequest(
	@field:NotBlank
	@field:Size(max = 50)
	val username: String,

	@field:NotEmpty
	@field:Size(max = 128)
	val password: String
)

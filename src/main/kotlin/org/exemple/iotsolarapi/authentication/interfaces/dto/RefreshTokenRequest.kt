package org.exemple.iotsolarapi.authentication.interfaces.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * Body of `/auth/refresh` and `/auth/logout`: `{"refreshToken": "..."}`.
 */
data class RefreshTokenRequest(
	@field:NotBlank
	@field:Size(max = 256)
	val refreshToken: String
)

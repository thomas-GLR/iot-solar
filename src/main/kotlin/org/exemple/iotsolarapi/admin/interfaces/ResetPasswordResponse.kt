package org.exemple.iotsolarapi.admin.interfaces

/**
 * Shown once to the admin, who gives it to the user. It is never stored in clear.
 */
data class ResetPasswordResponse(
	val temporaryPassword: String
)

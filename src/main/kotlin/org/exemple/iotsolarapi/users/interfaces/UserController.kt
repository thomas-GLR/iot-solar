package org.exemple.iotsolarapi.users.interfaces

import jakarta.validation.Valid
import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.users.service.UserService
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController


@RestController
@RequestMapping("/users")
@PreAuthorize("isAuthenticated()")
class UserController(
	private val userService: UserService
) {
	@GetMapping("/me")
	fun me(@AuthenticationPrincipal currentUser: UserDetails): CurrentUserDto =
		CurrentUserDto(
			username = currentUser.username,
			roles = currentUser.authorities.mapNotNull { it.authority }.sorted()
		)

	/**
	 * Change the password. Every session of the user is closed, on every device,
	 * and a new session is returned for this device.
	 */
	@PutMapping("/me/password")
	fun updatePassword(
		@AuthenticationPrincipal currentUser: UserDetails,
		@Valid @RequestBody changePasswordRequestDto: ChangePasswordRequestDto
	): AuthResponse {
		return userService.updatePassword(currentUser, changePasswordRequestDto)
	}
}

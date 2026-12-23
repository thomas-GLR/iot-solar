package org.exemple.iotsolarapi.authentication.interfaces

import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.exemple.iotsolarapi.authentication.interfaces.dto.AuthResponse
import org.exemple.iotsolarapi.authentication.interfaces.dto.LoginRequest
import org.exemple.iotsolarapi.authentication.interfaces.dto.RefreshTokenRequest
import org.exemple.iotsolarapi.authentication.interfaces.dto.RegisterRequest
import org.exemple.iotsolarapi.authentication.service.AuthService
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/auth")
class AuthController(
	private val authService: AuthService
) {
	@PostMapping("/login")
	fun login(@Valid @RequestBody loginRequest: LoginRequest, request: HttpServletRequest): AuthResponse {
		return authService.login(loginRequest.username, loginRequest.password, request.remoteAddr)
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	fun register(@Valid @RequestBody registerRequest: RegisterRequest, request: HttpServletRequest): AuthResponse {
		return authService.register(registerRequest.username, registerRequest.password, request.remoteAddr)
	}

	/**
	 * Exchange a refresh token for a new access token and a new refresh token. The refresh token sent is then dead.
	 */
	@PostMapping("/refresh")
	fun refreshToken(@Valid @RequestBody body: RefreshTokenRequest, request: HttpServletRequest): AuthResponse {
		return authService.refresh(body.refreshToken, request.remoteAddr)
	}

	/**
	 * Logout of this device. Public: it works with an expired access token.
	 */
	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun logout(@Valid @RequestBody body: RefreshTokenRequest) {
		authService.logout(body.refreshToken)
	}

	/**
	 * Logout of every device. Needs a valid access token.
	 */
	@PostMapping("/logout-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun logoutAll(@AuthenticationPrincipal currentUser: UserDetails) {
		authService.logoutEverywhere(currentUser.username)
	}
}

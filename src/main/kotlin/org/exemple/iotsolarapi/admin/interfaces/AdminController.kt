package org.exemple.iotsolarapi.admin.interfaces

import org.exemple.iotsolarapi.admin.service.AdminService
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin")
class AdminController(private val adminService: AdminService) {

	/**
	 * Give the user a random temporary password and close all its sessions.
	 */
	@PostMapping("/users/{id}/reset-password")
	fun resetPassword(@PathVariable id: Long): ResetPasswordResponse {
		return ResetPasswordResponse(adminService.resetPassword(id))
	}

	@PostMapping("/users/{id}/promote")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun promote(@PathVariable id: Long, @RequestBody promoteUserDto: PromoteUserDto) {
		adminService.promote(id, promoteUserDto)
	}

	@DeleteMapping("/users/{id}/clear-roles")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun clearRoles(@PathVariable id: Long) {
		adminService.clearRoles(id)
	}
}

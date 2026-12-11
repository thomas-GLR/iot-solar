package org.exemple.iotsolarapi.authentication.service

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.security.SecureRandom

/**
 * Rules for the new passwords (register, password change): any non-empty password is accepted.
 *
 * The only limit is technical: BCrypt only reads the first 72 bytes, and Spring Security refuses longer
 * passwords. Checked here so the client gets a 400 instead of a 500.
 */
object PasswordPolicy {
	const val MAX_BYTES = 72

	private const val TEMPORARY_PASSWORD_LENGTH = 20
	private const val TEMPORARY_PASSWORD_ALPHABET =
		"ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789-_!@#%"

	private val random = SecureRandom()

	/**
	 * @throws ResponseStatusException 400 if the password does not follow the rules.
	 */
	fun validate(password: String) {
		if (password.isEmpty()) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Le mot de passe est obligatoire")
		}

		if (!fitsBcrypt(password)) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Le mot de passe est trop long")
		}
	}

	fun fitsBcrypt(password: String): Boolean = password.toByteArray(Charsets.UTF_8).size <= MAX_BYTES

	/**
	 * A random password, given once to an admin who resets the password of a user.
	 */
	fun temporaryPassword(): String =
		(1..TEMPORARY_PASSWORD_LENGTH)
			.map { TEMPORARY_PASSWORD_ALPHABET[random.nextInt(TEMPORARY_PASSWORD_ALPHABET.length)] }
			.joinToString("")
}

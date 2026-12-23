package org.exemple.iotsolarapi.authentication.dao.model

import jakarta.persistence.*
import org.exemple.iotsolarapi.users.dao.model.User
import java.time.Instant
import java.util.UUID

/**
 * One refresh token. Only its SHA-256 hash is stored.
 *
 * All the tokens obtained from one login share a [familyId]: when a token already used is presented again,
 * the whole family is revoked.
 */
@Entity
@Table(name = "refresh_tokens")
@SequenceGenerator(
	name = "refresh_tokens_seq",
	sequenceName = "refresh_tokens_id_seq",
	allocationSize = 50
)
class RefreshToken(
	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "refresh_tokens_seq")
	@Column(name = "id", nullable = false)
	var id: Long? = null,

	@ManyToOne(fetch = FetchType.EAGER, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	val user: User,

	@Column(name = "token_hash", nullable = false, unique = true, length = 64)
	val tokenHash: String,

	@Column(name = "family_id", nullable = false)
	val familyId: UUID,

	@Column(name = "created_at", nullable = false)
	val createdAt: Instant,

	@Column(name = "expires_at", nullable = false)
	val expiresAt: Instant,

	@Column(name = "family_expires_at", nullable = false)
	val familyExpiresAt: Instant,

	@Column(name = "revoked_at")
	var revokedAt: Instant? = null,

	@Column(name = "replaced_by_id")
	var replacedById: Long? = null
) {
	fun isRevoked(): Boolean = revokedAt != null

	fun isExpired(now: Instant): Boolean = !now.isBefore(expiresAt) || !now.isBefore(familyExpiresAt)
}

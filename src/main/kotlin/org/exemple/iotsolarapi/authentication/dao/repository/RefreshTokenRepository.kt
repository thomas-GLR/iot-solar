package org.exemple.iotsolarapi.authentication.dao.repository

import jakarta.persistence.LockModeType
import org.exemple.iotsolarapi.authentication.dao.model.RefreshToken
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.Optional
import java.util.UUID

@Repository
interface RefreshTokenRepository : JpaRepository<RefreshToken, Long> {

	/**
	 * Locks the row: two refreshes with the same token are handled one after the other,
	 * so the second one is seen as a reuse.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
	fun findByTokenHashForUpdate(@Param("tokenHash") tokenHash: String): Optional<RefreshToken>

	fun findByTokenHash(tokenHash: String): Optional<RefreshToken>

	@Modifying
	@Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :familyId and t.revokedAt is null")
	fun revokeFamily(@Param("familyId") familyId: UUID, @Param("now") now: Instant): Int

	@Modifying
	@Query("update RefreshToken t set t.revokedAt = :now where t.user.id = :userId and t.revokedAt is null")
	fun revokeAllForUser(@Param("userId") userId: Long, @Param("now") now: Instant): Int

	@Modifying
	@Query("delete from RefreshToken t where t.expiresAt < :before or t.familyExpiresAt < :before")
	fun deleteExpiredBefore(@Param("before") before: Instant): Int
}

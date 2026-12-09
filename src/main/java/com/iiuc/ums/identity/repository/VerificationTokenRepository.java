package com.iiuc.ums.identity.repository;

import com.iiuc.ums.identity.entity.VerificationToken;
import com.iiuc.ums.identity.entity.VerificationToken.Purpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VerificationTokenRepository extends JpaRepository<VerificationToken, Long> {

    Optional<VerificationToken> findTopByUserIdAndPurposeOrderByCreatedAtDesc(Long userId, Purpose purpose);

    Optional<VerificationToken> findByTokenHashAndPurpose(String tokenHash, Purpose purpose);

    long countByUserIdAndPurposeAndCreatedAtAfter(Long userId, Purpose purpose, LocalDateTime since);

    /** Makes every unused code of this user/purpose unusable (so only the newest one works). */
    @Modifying
    @Query("update VerificationToken t set t.usedAt = :now where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
    int invalidateAll(@Param("userId") Long userId, @Param("purpose") Purpose purpose, @Param("now") LocalDateTime now);
}

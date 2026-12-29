package vn.ticketnow.account.password;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    boolean existsByUserIdAndCreatedAtAfter(Long userId, Instant time);

    @Query("select t.userId from PasswordResetToken t where t.tokenHash = :hash")
    Optional<Long> findUserId(String hash);

    /** Trả 1 nếu link còn dùng được và vừa được dùng. Hai request cùng lúc thì chỉ một bên nhận được 1. */
    @Modifying
    @Query("""
            update PasswordResetToken t set t.usedAt = :now
            where t.tokenHash = :hash and t.usedAt is null and t.expiresAt > :now
            """)
    int consume(String hash, Instant now);

    @Modifying
    @Query("update PasswordResetToken t set t.usedAt = :now where t.userId = :userId and t.usedAt is null")
    void cancelAllOfUser(Long userId, Instant now);
}

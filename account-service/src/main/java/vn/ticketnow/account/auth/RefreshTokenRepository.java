package vn.ticketnow.account.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Trả 1 nếu token còn dùng được và vừa bị hủy. Hai request cùng lúc thì chỉ một bên nhận được 1. */
    @Modifying
    @Query("""
            update RefreshToken t set t.revokedAt = :now
            where t.tokenHash = :hash and t.revokedAt is null and t.expiresAt > :now
            """)
    int revokeActive(String hash, Instant now);

    @Query("select t.userId from RefreshToken t where t.tokenHash = :hash")
    Optional<Long> findUserId(String hash);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    void revokeAllOfUser(Long userId, Instant now);

    @Modifying
    @Query("""
            update RefreshToken t set t.revokedAt = :now
            where t.userId = :userId and t.revokedAt is null and t.tokenHash <> :keepHash
            """)
    void revokeOthersOfUser(Long userId, String keepHash, Instant now);
}

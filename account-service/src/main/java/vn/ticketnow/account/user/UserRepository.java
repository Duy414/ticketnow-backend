package vn.ticketnow.account.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query("select u.id from User u where u.email = :email")
    Optional<Long> findIdByEmail(String email);

    /** Khóa dòng để các lần đăng nhập cùng lúc vào một tài khoản phải chờ nhau. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(Long id);

    boolean existsByRole(Role role);

    boolean existsByIdAndRoleAndStatus(Long id, Role role, UserStatus status);

    @Query("select u.id from User u where u.role = :role")
    List<Long> findIdsByRole(Role role);

    /** pattern là mẫu LIKE, dùng ! để escape. Tham số null thì bỏ qua điều kiện đó. */
    @Query("""
            select u from User u
            where (:role is null or u.role = :role)
              and (:pattern is null or u.email like :pattern escape '!' or u.fullName like :pattern escape '!')
            order by u.id desc
            """)
    Page<User> search(String pattern, Role role, Pageable pageable);
}

package vn.ticketnow.account.user;

import java.util.Optional;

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
}

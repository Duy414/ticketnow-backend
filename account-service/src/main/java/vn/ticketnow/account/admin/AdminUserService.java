package vn.ticketnow.account.admin;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.ticketnow.account.auth.RefreshTokenRepository;
import vn.ticketnow.account.common.ConflictException;
import vn.ticketnow.account.common.NotFoundException;
import vn.ticketnow.account.common.PageResponse;
import vn.ticketnow.account.user.Role;
import vn.ticketnow.account.user.User;
import vn.ticketnow.account.user.UserRepository;
import vn.ticketnow.account.user.UserStatus;

@Service
public class AdminUserService {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;

    public AdminUserService(UserRepository users, RefreshTokenRepository refreshTokens) {
        this.users = users;
        this.refreshTokens = refreshTokens;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> list(int page, int size, String search, Role role) {
        String pattern = search == null || search.isBlank() ? null : "%" + escapeLike(search.strip()) + "%";
        return PageResponse.from(users.search(pattern, role, PageRequest.of(page, size))
                .map(AdminUserResponse::from));
    }

    @Transactional
    public AdminUserResponse changeRole(long actorId, long userId, Role role) {
        return change(actorId, userId, user -> {
            if (actorId == userId && role != Role.ADMIN) {
                throw new ConflictException("Bạn không thể tự hạ quyền của mình.");
            }
            if (user.getRole() != role) {
                user.changeRole(role);
                refreshTokens.revokeAllOfUser(userId, Instant.now());
            }
        });
    }

    @Transactional
    public AdminUserResponse changeStatus(long actorId, long userId, UserStatus status) {
        return change(actorId, userId, user -> {
            if (status == UserStatus.ACTIVE) {
                user.unlock();
                return;
            }
            if (actorId == userId) {
                throw new ConflictException("Bạn không thể tự khóa tài khoản của mình.");
            }
            user.lock();
            refreshTokens.revokeAllOfUser(userId, Instant.now());
        });
    }

    /**
     * Khóa mọi ADMIN và người bị đổi, từng dòng theo id tăng dần để không deadlock.
     * Nhờ vậy hai admin không thể cùng lúc hạ quyền nhau. Luôn khóa users trước, refresh_tokens sau.
     */
    private AdminUserResponse change(long actorId, long userId, Consumer<User> action) {
        TreeSet<Long> ids = new TreeSet<>(users.findIdsByRole(Role.ADMIN));
        ids.add(userId);
        List<User> locked = ids.stream().map(users::findByIdForUpdate).flatMap(Optional::stream).toList();

        // Người gọi có thể vừa bị admin khác khóa hoặc hạ quyền trong lúc chờ.
        if (find(locked, actorId).filter(User::isActiveAdmin).isEmpty()) {
            throw new AccessDeniedException("Người gọi không còn là ADMIN đang hoạt động");
        }
        User user = find(locked, userId).orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng."));
        action.accept(user);
        if (locked.stream().noneMatch(User::isActiveAdmin)) {
            throw new ConflictException("Phải còn ít nhất một quản trị viên đang hoạt động.");
        }
        return AdminUserResponse.from(user);
    }

    private static Optional<User> find(List<User> users, long id) {
        return users.stream().filter(u -> u.getId() == id).findFirst();
    }

    /** Để % và _ được tìm như chữ thường. Ký tự ! khớp với phần escape trong UserRepository.search. */
    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

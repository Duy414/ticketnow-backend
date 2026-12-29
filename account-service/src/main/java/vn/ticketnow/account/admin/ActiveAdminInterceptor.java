package vn.ticketnow.account.admin;

import java.security.Principal;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import vn.ticketnow.account.user.Role;
import vn.ticketnow.account.user.UserRepository;
import vn.ticketnow.account.user.UserStatus;

/** Kiểm tra lại database, để admin vừa bị khóa hoặc hạ quyền mất quyền ngay chứ không chờ token hết hạn. */
@Component
public class ActiveAdminInterceptor implements HandlerInterceptor {

    private final UserRepository users;

    public ActiveAdminInterceptor(UserRepository users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Principal caller = request.getUserPrincipal();
        if (caller == null || !users.existsByIdAndRoleAndStatus(
                Long.valueOf(caller.getName()), Role.ADMIN, UserStatus.ACTIVE)) {
            throw new AccessDeniedException("Người gọi không còn là ADMIN đang hoạt động");
        }
        return true;
    }
}

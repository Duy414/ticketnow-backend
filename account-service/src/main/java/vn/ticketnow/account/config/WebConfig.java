package vn.ticketnow.account.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import vn.ticketnow.account.admin.ActiveAdminInterceptor;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final ActiveAdminInterceptor activeAdminInterceptor;

    public WebConfig(ActiveAdminInterceptor activeAdminInterceptor) {
        this.activeAdminInterceptor = activeAdminInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(activeAdminInterceptor).addPathPatterns("/api/account/admin/**");
    }
}

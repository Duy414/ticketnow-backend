package vn.ticketnow.account.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/** Thêm nút Authorize trên Swagger để dán access token. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "account-service", version = "v1"),
        security = @SecurityRequirement(name = "accessToken"))
@SecurityScheme(name = "accessToken", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT",
        description = "Dán accessToken nhận được khi đăng nhập, không cần gõ chữ Bearer.")
public class OpenApiConfig {
}

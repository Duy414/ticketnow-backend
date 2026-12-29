package vn.ticketnow.account.config;

import java.time.Duration;
import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/** Ký và kiểm tra access token bằng HS256, khóa lấy từ biến JWT_SECRET. */
@Configuration
public class JwtConfig {

    private static final int MIN_KEY_BYTES = 32;

    /** Thông báo lỗi chỉ nói sai ở đâu, không kèm giá trị hay lỗi gốc vì có thể làm lộ khóa. */
    @Bean
    SecretKey jwtKey(@Value("${app.jwt.secret}") String secret) {
        if (secret.isBlank()) {
            throw new IllegalStateException("Chưa đặt biến JWT_SECRET.");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(secret.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT_SECRET không đúng định dạng Base64.");
        }
        if (key.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET quá ngắn, sau khi giải mã Base64 phải có ít nhất " + MIN_KEY_BYTES + " byte.");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        // Mặc định Spring cho token sống thêm 60 giây. Bỏ đi để hạn đúng 15 phút.
        decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
        return decoder;
    }
}

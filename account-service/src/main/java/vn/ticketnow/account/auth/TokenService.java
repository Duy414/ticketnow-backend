package vn.ticketnow.account.auth;

import java.time.Duration;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import vn.ticketnow.account.common.SecureTokens;
import vn.ticketnow.account.user.User;

/** Tạo access token (JWT) và refresh token (chuỗi ngẫu nhiên). */
@Service
class TokenService {

    static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(15);
    static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenRepository refreshTokens;

    TokenService(JwtEncoder jwtEncoder, RefreshTokenRepository refreshTokens) {
        this.jwtEncoder = jwtEncoder;
        this.refreshTokens = refreshTokens;
    }

    IssuedTokens issue(User user, Instant now) {
        String refreshToken = SecureTokens.generate();
        refreshTokens.save(new RefreshToken(user.getId(), SecureTokens.hash(refreshToken), now.plus(REFRESH_TOKEN_TTL)));
        return new IssuedTokens(accessToken(user, now), refreshToken);
    }

    private String accessToken(User user, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiresAt(now.plus(ACCESS_TOKEN_TTL))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}

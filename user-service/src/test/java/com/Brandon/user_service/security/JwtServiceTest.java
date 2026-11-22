package com.Brandon.user_service.security;

import com.Brandon.user_service.user.User;
import com.Brandon.user_service.user.UserType;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final SecurityConfig config = new SecurityConfig();
    private final SecretKey key = config.jwtSecretKey("test-secret-that-is-at-least-32-bytes-long");
    private final JwtService jwtService = new JwtService(config.jwtEncoder(key), Duration.ofHours(1), "ledger-user-service");
    private final JwtDecoder decoder = config.jwtDecoder(key);

    @Test
    void issuedTokenCarriesUserIdAndRole() {
        User user = user(UserType.ADMIN);

        Jwt jwt = decoder.decode(jwtService.issue(user).value());

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("a@example.com");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ledger-user-service");
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        SecretKey otherKey = config.jwtSecretKey("a-completely-different-secret-0123456789");
        String token = new JwtService(config.jwtEncoder(otherKey), Duration.ofHours(1), "ledger-user-service")
                .issue(user(UserType.NORMAL)).value();

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void roleClaimBecomesSpringAuthority() {
        Jwt jwt = decoder.decode(jwtService.issue(user(UserType.ADMIN)).value());

        var auth = config.jwtAuthenticationConverter().convert(jwt);

        assertThat(auth.getAuthorities()).extracting("authority").contains("ROLE_ADMIN").doesNotContain("ROLE_NORMAL");
    }

    @Test
    void shortSecretsAreRefused() {
        assertThatThrownBy(() -> config.jwtSecretKey("too-short")).isInstanceOf(IllegalStateException.class);
    }

    private static User user(UserType type) {
        User user = new User("a@example.com", "hash", "A");
        user.setUserType(type);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}

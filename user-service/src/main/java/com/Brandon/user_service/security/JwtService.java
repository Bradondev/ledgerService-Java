package com.Brandon.user_service.security;

import com.Brandon.user_service.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

// Issues the signed access tokens (HS256 JWTs). ledger-service verifies them
// with the same shared secret, so the two services never need to call each
// other to check who a request belongs to.
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final Duration ttl;
    private final String issuer;

    public JwtService(JwtEncoder jwtEncoder,
                      @Value("${app.jwt.ttl}") Duration ttl,
                      @Value("${app.jwt.issuer}") String issuer) {
        this.jwtEncoder = jwtEncoder;
        this.ttl = ttl;
        this.issuer = issuer;
    }

    public IssuedToken issue(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ttl);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("name", user.getDisplayName())
                // The single source of truth for RBAC in both services.
                .claim("role", user.getUserType().name())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    public record IssuedToken(String value, Instant expiresAt) {
    }
}

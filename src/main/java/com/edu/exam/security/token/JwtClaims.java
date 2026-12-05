package com.edu.exam.security.token;

import com.edu.exam.user.entity.UserRole;
import java.time.Instant;
import java.util.UUID;

/**
 * Dữ liệu payload đã giải mã và xác thực từ JWT.
 */
public record JwtClaims(
        UUID userId,
        String username,
        UserRole role,
        String tokenType,
        String jti,
        Instant issuedAt,
        Instant expiresAt,
        String issuer
) {
}

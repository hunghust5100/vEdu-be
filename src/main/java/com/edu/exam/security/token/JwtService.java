package com.edu.exam.security.token;

import com.edu.exam.config.JwtProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dịch vụ tự triển khai tạo và xác thực JWT chuẩn RFC 7519 sử dụng thuật toán HMAC-SHA256.
 */
@Service
@RequiredArgsConstructor
public class JwtService {

    public static final String TOKEN_TYPE_ACCESS = "ACCESS";
    public static final String TOKEN_TYPE_REFRESH = "REFRESH";

    private static final String ALGORITHM_HS256 = "HS256";
    private static final String HEADER_TYPE_JWT = "JWT";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

    private final JwtProperties jwtProperties;
    private final JsonMapper jsonMapper;

    public record GeneratedToken(String token, JwtClaims claims) {
    }

    private record JwtHeader(String alg, String typ) {
    }

    private record JwtPayload(
            String sub,
            String username,
            String role,
            String typ,
            String jti,
            String iss,
            long iat,
            long iatMs,
            long exp
    ) {
    }

    public GeneratedToken generateAccessToken(User user) {
        return generateToken(user, TOKEN_TYPE_ACCESS, jwtProperties.getAccessTokenExpirationSeconds());
    }

    public GeneratedToken generateRefreshToken(User user) {
        return generateToken(user, TOKEN_TYPE_REFRESH, jwtProperties.getRefreshTokenExpirationSeconds());
    }

    public JwtClaims parseAndVerify(String token, String expectedTokenType) {
        if (token == null || token.isBlank()) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }

        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }

        JwtHeader header = decodeJson(parts[0], JwtHeader.class);
        if (!ALGORITHM_HS256.equals(header.alg()) || !HEADER_TYPE_JWT.equals(header.typ())) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }

        byte[] expectedSignature = sign(parts[0] + "." + parts[1]);
        byte[] actualSignature = decodeBase64Url(parts[2]);
        if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }

        JwtPayload payload = decodeJson(parts[1], JwtPayload.class);
        JwtClaims claims = validateAndBuildClaims(payload, expectedTokenType);

        if (Instant.now().isAfter(claims.expiresAt())) {
            throw new AppException(ErrorCode.AUTH_TOKEN_EXPIRED);
        }

        return claims;
    }

    private GeneratedToken generateToken(User user, String tokenType, long expirationSeconds) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(expirationSeconds);
        String jti = UUID.randomUUID().toString();

        JwtHeader header = new JwtHeader(ALGORITHM_HS256, HEADER_TYPE_JWT);
        JwtPayload payload = new JwtPayload(
                user.getId().toString(),
                user.getUsername(),
                user.getRole().name(),
                tokenType,
                jti,
                jwtProperties.getIssuer(),
                issuedAt.getEpochSecond(),
                issuedAt.toEpochMilli(),
                expiresAt.getEpochSecond()
        );

        String headerEncoded = encodeJson(header);
        String payloadEncoded = encodeJson(payload);
        String signingInput = headerEncoded + "." + payloadEncoded;
        String signatureEncoded = BASE64_URL_ENCODER.encodeToString(sign(signingInput));

        JwtClaims claims = new JwtClaims(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                tokenType,
                jti,
                Instant.ofEpochMilli(payload.iatMs()),
                Instant.ofEpochSecond(payload.exp()),
                payload.iss()
        );
        return new GeneratedToken(signingInput + "." + signatureEncoded, claims);
    }

    private JwtClaims validateAndBuildClaims(JwtPayload payload, String expectedTokenType) {
        if (payload == null
                || !jwtProperties.getIssuer().equals(payload.iss())
                || !expectedTokenType.equals(payload.typ())
                || payload.sub() == null
                || payload.sub().isBlank()
                || payload.role() == null
                || payload.role().isBlank()
                || payload.jti() == null
                || payload.jti().isBlank()
                || payload.username() == null
                || payload.username().isBlank()) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }

        try {
            UUID userId = UUID.fromString(payload.sub());
            UserRole role = UserRole.valueOf(payload.role());
            Instant issuedAt = payload.iatMs() > 0
                    ? Instant.ofEpochMilli(payload.iatMs())
                    : Instant.ofEpochSecond(payload.iat());
            return new JwtClaims(
                    userId,
                    payload.username(),
                    role,
                    payload.typ(),
                    payload.jti(),
                    issuedAt,
                    Instant.ofEpochSecond(payload.exp()),
                    payload.iss()
            );
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }
    }

    private String encodeJson(Object value) {
        try {
            byte[] jsonBytes = jsonMapper.writeValueAsBytes(value);
            return BASE64_URL_ENCODER.encodeToString(jsonBytes);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Failed to serialize JWT segment", ex);
        }
    }

    private <T> T decodeJson(String encoded, Class<T> targetType) {
        byte[] decodedBytes = decodeBase64Url(encoded);
        try {
            return jsonMapper.readValue(decodedBytes, targetType);
        } catch (JacksonException ex) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }
    }

    private byte[] decodeBase64Url(String encoded) {
        try {
            return BASE64_URL_DECODER.decode(encoded);
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN);
        }
    }

    private byte[] sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(
                    jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM
            );
            mac.init(keySpec);
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }
}

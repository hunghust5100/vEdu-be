package com.edu.exam.ocr.service;

import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Xác thực chữ ký {@code X-Webhook-Signature: sha256=<hex>} do {@code ai-service} ký bằng HMAC-SHA256
 * (so sánh hằng thời gian chống timing attack, khớp tuyệt đối {@code app/core/security.py::sign_webhook_payload}).
 */
@Component
@RequiredArgsConstructor
public class OcrWebhookVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    private final AiServiceProperties properties;

    public String sign(byte[] rawBody) {
        String secret = properties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.ai-service.webhook-secret must be configured");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(rawBody);
            return SIGNATURE_PREFIX + HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 webhook signature", ex);
        }
    }

    public void verifyOrThrow(byte[] rawBody, String signatureHeader) {
        String secret = properties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new AppException(
                    ErrorCode.WEBHOOK_SIGNATURE_INVALID,
                    "Webhook secret is not configured on backend-service"
            );
        }
        if (signatureHeader == null || !signatureHeader.trim().startsWith(SIGNATURE_PREFIX)) {
            throw new AppException(ErrorCode.WEBHOOK_SIGNATURE_INVALID, "Missing or malformed X-Webhook-Signature");
        }

        String expected = sign(rawBody);
        String actual = signatureHeader.trim();
        boolean matched = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            throw new AppException(ErrorCode.WEBHOOK_SIGNATURE_INVALID);
        }
    }
}

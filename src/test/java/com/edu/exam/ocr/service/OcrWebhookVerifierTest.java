package com.edu.exam.ocr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OcrWebhookVerifierTest {

    private OcrWebhookVerifier verifier;

    @BeforeEach
    void setUp() {
        AiServiceProperties props = new AiServiceProperties();
        props.setWebhookSecret("my-super-secret");
        verifier = new OcrWebhookVerifier(props);
    }

    @Test
    void verifyOrThrow_acceptsValidHmacSha256Signature() {
        byte[] body = "{\"event\":\"job.completed\",\"job_id\":\"123\"}".getBytes(StandardCharsets.UTF_8);
        String sig = verifier.sign(body);

        assertThat(sig).startsWith("sha256=");
        verifier.verifyOrThrow(body, sig);
    }

    @Test
    void verifyOrThrow_rejectsTamperedOrMissingSignature() {
        byte[] body = "{\"event\":\"job.completed\"}".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> verifier.verifyOrThrow(body, null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.WEBHOOK_SIGNATURE_INVALID);

        assertThatThrownBy(() -> verifier.verifyOrThrow(body, "sha256=deadbeef"))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.WEBHOOK_SIGNATURE_INVALID);
    }
}

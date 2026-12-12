package com.edu.exam.ocr.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.ocr.service.OcrJobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller nhận callback Webhook bất đồng bộ từ {@code ai-service} (xác thực qua chữ ký HMAC-SHA256).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/webhooks")
@RequiredArgsConstructor
@Tag(name = "Webhooks", description = "Tiếp nhận callback bất đồng bộ từ AI Service")
public class AiWebhookController {

    private final OcrJobService ocrJobService;

    @PostMapping("/ai-service")
    @Operation(summary = "Nhận callback job.completed / job.failed từ AI Service (xác thực X-Webhook-Signature)")
    public ResponseEntity<ApiResponse<Void>> handleAiServiceWebhook(
            @RequestBody byte[] rawBody,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestHeader(value = "X-Webhook-Event", required = false) String event
    ) {
        ocrJobService.handleAiWebhook(rawBody, signature, event);
        return ResponseEntity.ok(ApiResponse.okMessage("Webhook processed successfully"));
    }
}

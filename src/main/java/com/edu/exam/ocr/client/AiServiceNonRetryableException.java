package com.edu.exam.ocr.client;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;

/**
 * Lỗi từ {@code ai-service} thuộc nhóm không thể phục hồi bằng retry tự động (HTTP 400, 401, 403, 404, 422).
 */
public class AiServiceNonRetryableException extends AppException {

    public AiServiceNonRetryableException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}

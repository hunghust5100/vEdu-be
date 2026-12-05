package com.edu.exam.common.response;

import com.edu.exam.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

/**
 * Định dạng phản hồi chuẩn cho toàn bộ REST API (dùng chung cho cả kết quả thành công và lỗi).
 *
 * @param <T> kiểu dữ liệu của trường data trả về
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private final boolean success;
    private final String code;
    private final String message;
    private final T data;
    private final List<FieldErrorDetail> errors;
    private final String path;
    private final Instant timestamp;

    public record FieldErrorDetail(String field, String message, Object rejectedValue) {
    }

    public static <T> ApiResponse<T> ok(T data) {
        return ok(data, ErrorCode.SUCCESS.getMessage());
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .code(ErrorCode.SUCCESS.getCode())
                .message(message)
                .data(data)
                .timestamp(Instant.now())
                .build();
    }

    public static ApiResponse<Void> okMessage(String message) {
        return ApiResponse.<Void>builder()
                .success(true)
                .code(ErrorCode.SUCCESS.getCode())
                .message(message)
                .timestamp(Instant.now())
                .build();
    }

    public static ApiResponse<Void> error(ErrorCode errorCode, String message, String path) {
        return ApiResponse.<Void>builder()
                .success(false)
                .code(errorCode.getCode())
                .message(message)
                .path(path)
                .timestamp(Instant.now())
                .build();
    }

    public static ApiResponse<Void> validationError(
            String message,
            List<FieldErrorDetail> errors,
            String path
    ) {
        return ApiResponse.<Void>builder()
                .success(false)
                .code(ErrorCode.VALIDATION_ERROR.getCode())
                .message(message)
                .errors(errors)
                .path(path)
                .timestamp(Instant.now())
                .build();
    }
}

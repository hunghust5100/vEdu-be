package com.edu.exam.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * Danh mục mã lỗi tập trung, ánh xạ giữa HttpStatus, mã lỗi nghiệp vụ và thông báo mặc định.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    SUCCESS(HttpStatus.OK, "SUCCESS", "Request processed successfully"),

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid request"),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method not allowed"),
    CONFLICT(HttpStatus.CONFLICT, "CONFLICT", "Resource conflict"),
    DATA_INTEGRITY_VIOLATION(
            HttpStatus.CONFLICT,
            "DATA_INTEGRITY_VIOLATION",
            "Data constraint violation"
    ),
    INTERNAL_ERROR(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_ERROR",
            "An unexpected internal error occurred"
    ),

    USER_EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "USER_EMAIL_ALREADY_EXISTS", "Email already exists"),
    USER_USERNAME_ALREADY_EXISTS(
            HttpStatus.CONFLICT,
            "USER_USERNAME_ALREADY_EXISTS",
            "Username already exists"
    ),
    USER_PHONE_ALREADY_EXISTS(
            HttpStatus.CONFLICT,
            "USER_PHONE_ALREADY_EXISTS",
            "Phone number already exists"
    ),
    USER_INVALID_CURRENT_PASSWORD(
            HttpStatus.BAD_REQUEST,
            "USER_INVALID_CURRENT_PASSWORD",
            "Current password is incorrect"
    ),
    USER_NEW_PASSWORD_SAME_AS_CURRENT(
            HttpStatus.BAD_REQUEST,
            "USER_NEW_PASSWORD_SAME_AS_CURRENT",
            "New password must be different from current password"
    ),

    AUTH_INVALID_CREDENTIALS(
            HttpStatus.UNAUTHORIZED,
            "AUTH_INVALID_CREDENTIALS",
            "Invalid username/email or password"
    ),
    AUTH_INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_TOKEN", "Invalid token"),
    AUTH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_EXPIRED", "Token has expired"),
    AUTH_ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_LOCKED", "Account is locked"),
    AUTH_ACCOUNT_TEMPORARILY_LOCKED(
            HttpStatus.LOCKED,
            "AUTH_ACCOUNT_TEMPORARILY_LOCKED",
            "Account is temporarily locked due to too many failed login attempts"
    ),
    AUTH_ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_DISABLED", "Account is not active"),

    FILE_EMPTY(HttpStatus.BAD_REQUEST, "FILE_EMPTY", "Uploaded file must not be empty"),
    FILE_TOO_LARGE(
            HttpStatus.CONTENT_TOO_LARGE,
            "FILE_TOO_LARGE",
            "File size exceeds the maximum allowed limit"
    ),
    FILE_UNSUPPORTED_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "FILE_UNSUPPORTED_TYPE",
            "Unsupported file type"
    ),
    FILE_INVALID_NAME(HttpStatus.BAD_REQUEST, "FILE_INVALID_NAME", "Invalid file name"),
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "File not found"),
    FILE_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "FILE_INVALID_STATE",
            "File is not in a valid state for this operation"
    ),
    FILE_CATEGORY_NOT_ALLOWED(
            HttpStatus.FORBIDDEN,
            "FILE_CATEGORY_NOT_ALLOWED",
            "You do not have permission to upload files in this category"
    ),
    STORAGE_OPERATION_FAILED(
            HttpStatus.BAD_GATEWAY,
            "STORAGE_OPERATION_FAILED",
            "Object storage operation failed"
    );

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}

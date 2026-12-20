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
    ),

    CONTENT_INVALID(HttpStatus.BAD_REQUEST, "CONTENT_INVALID", "Invalid rich content blocks"),
    MEDIA_REFERENCE_INVALID(
            HttpStatus.BAD_REQUEST,
            "MEDIA_REFERENCE_INVALID",
            "Referenced media file is invalid or inaccessible"
    ),

    QUESTION_NOT_FOUND(HttpStatus.NOT_FOUND, "QUESTION_NOT_FOUND", "Question not found"),
    QUESTION_INVALID_PAYLOAD(
            HttpStatus.BAD_REQUEST,
            "QUESTION_INVALID_PAYLOAD",
            "Question payload does not match question type or validation rules"
    ),
    QUESTION_INVALID_ANSWER(
            HttpStatus.BAD_REQUEST,
            "QUESTION_INVALID_ANSWER",
            "Question answer does not match question options or structure"
    ),
    QUESTION_IN_USE(
            HttpStatus.CONFLICT,
            "QUESTION_IN_USE",
            "Question is currently used in one or more published exams"
    ),

    QUESTION_GROUP_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "QUESTION_GROUP_NOT_FOUND",
            "Question group not found"
    ),
    QUESTION_GROUP_INVALID(
            HttpStatus.BAD_REQUEST,
            "QUESTION_GROUP_INVALID",
            "Invalid question group configuration"
    ),
    QUESTION_GROUP_IN_USE(
            HttpStatus.CONFLICT,
            "QUESTION_GROUP_IN_USE",
            "Question group is currently used in one or more published exams"
    ),

    EXAM_NOT_FOUND(HttpStatus.NOT_FOUND, "EXAM_NOT_FOUND", "Exam not found"),
    EXAM_SECTION_NOT_FOUND(HttpStatus.NOT_FOUND, "EXAM_SECTION_NOT_FOUND", "Exam section not found"),
    EXAM_SECTION_ITEM_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "EXAM_SECTION_ITEM_NOT_FOUND",
            "Exam section item not found"
    ),
    EXAM_INVALID_STATE(HttpStatus.BAD_REQUEST, "EXAM_INVALID_STATE", "Invalid exam state transition"),
    EXAM_INVALID_ITEM(HttpStatus.BAD_REQUEST, "EXAM_INVALID_ITEM", "Invalid exam section item"),
    EXAM_IN_USE(HttpStatus.CONFLICT, "EXAM_IN_USE", "Exam is currently in use"),

    OCR_JOB_NOT_FOUND(HttpStatus.NOT_FOUND, "OCR_JOB_NOT_FOUND", "OCR job not found"),
    OCR_JOB_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "OCR_JOB_INVALID_STATE",
            "OCR job is not in a valid state for this operation"
    ),
    OCR_SOURCE_FILE_INVALID(
            HttpStatus.BAD_REQUEST,
            "OCR_SOURCE_FILE_INVALID",
            "OCR source file must be an active PDF document"
    ),
    OCR_ALREADY_IMPORTED(
            HttpStatus.CONFLICT,
            "OCR_ALREADY_IMPORTED",
            "This OCR job has already been imported into an exam"
    ),
    OCR_IMPORT_INVALID(
            HttpStatus.BAD_REQUEST,
            "OCR_IMPORT_INVALID",
            "OCR output payload is invalid or incomplete for exam import"
    ),
    AI_SERVICE_UNAVAILABLE(
            HttpStatus.BAD_GATEWAY,
            "AI_SERVICE_UNAVAILABLE",
            "AI service is currently unavailable"
    ),
    AI_SERVICE_ERROR(
            HttpStatus.BAD_GATEWAY,
            "AI_SERVICE_ERROR",
            "AI service returned an error"
    ),
    WEBHOOK_SIGNATURE_INVALID(
            HttpStatus.UNAUTHORIZED,
            "WEBHOOK_SIGNATURE_INVALID",
            "Invalid webhook signature"
    ),

    OUTBOX_EVENT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "OUTBOX_EVENT_NOT_FOUND",
            "Outbox event not found"
    ),
    OUTBOX_EVENT_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "OUTBOX_EVENT_INVALID_STATE",
            "Outbox event is not in a valid state for this operation"
    ),

    TOPIC_NOT_FOUND(HttpStatus.NOT_FOUND, "TOPIC_NOT_FOUND", "Topic not found"),
    TOPIC_ALREADY_EXISTS(HttpStatus.CONFLICT, "TOPIC_ALREADY_EXISTS", "Topic already exists"),
    TOPIC_INVALID_HIERARCHY(HttpStatus.BAD_REQUEST, "TOPIC_INVALID_HIERARCHY", "Invalid topic hierarchy"),
    TOPIC_IN_USE(HttpStatus.CONFLICT, "TOPIC_IN_USE", "Topic is currently in use"),

    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", "Question comment not found"),
    COMMENT_INVALID_PARENT(HttpStatus.BAD_REQUEST, "COMMENT_INVALID_PARENT", "Invalid parent comment"),
    COMMENT_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "COMMENT_INVALID_STATE",
            "Comment is not in a valid state for this operation"
    ),

    EXAM_MATRIX_NOT_FOUND(HttpStatus.NOT_FOUND, "EXAM_MATRIX_NOT_FOUND", "Exam matrix not found"),
    EXAM_MATRIX_INVALID(
            HttpStatus.BAD_REQUEST,
            "EXAM_MATRIX_INVALID",
            "Invalid exam matrix definition"
    ),
    EXAM_MATRIX_INSUFFICIENT_QUESTIONS(
            HttpStatus.CONFLICT,
            "EXAM_MATRIX_INSUFFICIENT_QUESTIONS",
            "Not enough matching questions or question groups to satisfy exam matrix"
    ),

    CLASSROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "CLASSROOM_NOT_FOUND", "Classroom not found"),
    CLASSROOM_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "CLASSROOM_INVALID_STATE",
            "Classroom is not in a valid state for this operation"
    ),
    CLASSROOM_JOIN_CODE_INVALID(
            HttpStatus.BAD_REQUEST,
            "CLASSROOM_JOIN_CODE_INVALID",
            "Invalid or disabled classroom join code"
    ),
    CLASSROOM_FULL(HttpStatus.CONFLICT, "CLASSROOM_FULL", "Classroom has reached maximum student capacity"),
    CLASSROOM_IN_USE(HttpStatus.CONFLICT, "CLASSROOM_IN_USE", "Classroom is currently in use"),
    CLASSROOM_MEMBER_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "CLASSROOM_MEMBER_NOT_FOUND",
            "Classroom member not found"
    ),
    CLASSROOM_MEMBER_ALREADY_EXISTS(
            HttpStatus.CONFLICT,
            "CLASSROOM_MEMBER_ALREADY_EXISTS",
            "User is already a member or has a pending request in this classroom"
    ),
    CLASSROOM_MEMBER_INVALID(
            HttpStatus.BAD_REQUEST,
            "CLASSROOM_MEMBER_INVALID",
            "Invalid classroom member operation"
    ),

    COURSE_NOT_FOUND(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found"),
    COURSE_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "COURSE_INVALID_STATE",
            "Course is not in a valid state for this operation"
    ),
    COURSE_CHAPTER_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "COURSE_CHAPTER_NOT_FOUND",
            "Course chapter not found"
    ),
    LESSON_NOT_FOUND(HttpStatus.NOT_FOUND, "LESSON_NOT_FOUND", "Lesson not found"),
    LESSON_LOCKED(HttpStatus.FORBIDDEN, "LESSON_LOCKED", "Lesson is currently locked"),
    LESSON_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "LESSON_ITEM_NOT_FOUND", "Lesson item not found"),
    LESSON_ITEM_INVALID(HttpStatus.BAD_REQUEST, "LESSON_ITEM_INVALID", "Invalid lesson item configuration"),

    EXAM_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "EXAM_SESSION_NOT_FOUND", "Exam session not found"),
    EXAM_SESSION_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "EXAM_SESSION_INVALID_STATE",
            "Exam session is not in a valid state for this operation"
    ),
    EXAM_SESSION_IN_USE(HttpStatus.CONFLICT, "EXAM_SESSION_IN_USE", "Exam session is currently in use"),
    EXAM_SESSION_NOT_OPEN(HttpStatus.FORBIDDEN, "EXAM_SESSION_NOT_OPEN", "Exam session is not open yet"),
    EXAM_SESSION_CLOSED(HttpStatus.FORBIDDEN, "EXAM_SESSION_CLOSED", "Exam session is closed"),
    EXAM_SESSION_PASSWORD_INVALID(
            HttpStatus.FORBIDDEN,
            "EXAM_SESSION_PASSWORD_INVALID",
            "Invalid exam session access password"
    ),
    EXAM_SESSION_MAX_ATTEMPTS_REACHED(
            HttpStatus.CONFLICT,
            "EXAM_SESSION_MAX_ATTEMPTS_REACHED",
            "Maximum number of attempts reached for this exam session"
    ),

    ATTEMPT_NOT_FOUND(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Exam attempt not found"),
    ATTEMPT_INVALID_STATE(
            HttpStatus.BAD_REQUEST,
            "ATTEMPT_INVALID_STATE",
            "Exam attempt is not in a valid state for this operation"
    ),
    ATTEMPT_EXPIRED(HttpStatus.CONFLICT, "ATTEMPT_EXPIRED", "Exam attempt time limit has expired"),
    ATTEMPT_ANSWER_NOT_FOUND(HttpStatus.NOT_FOUND, "ATTEMPT_ANSWER_NOT_FOUND", "Attempt answer not found"),
    ATTEMPT_CHECK_NOT_ALLOWED(
            HttpStatus.FORBIDDEN,
            "ATTEMPT_CHECK_NOT_ALLOWED",
            "Instant answer checking is not allowed for this attempt"
    ),

    GRADING_RESULT_HIDDEN(
            HttpStatus.FORBIDDEN,
            "GRADING_RESULT_HIDDEN",
            "Results for this exam session are not currently visible"
    ),
    GRADING_INVALID_SCORE(
            HttpStatus.BAD_REQUEST,
            "GRADING_INVALID_SCORE",
            "Awarded score must be within allowed bounds"
    );

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}

package com.edu.exam.security.rbac;

/**
 * Danh mục quyền chi tiết phục vụ phân quyền RBAC trong hệ thống.
 */
public enum Permission {
    USER_READ,
    USER_CREATE,
    USER_UPDATE,
    USER_DELETE,
    USER_STATUS_UPDATE,
    EXAM_READ,
    EXAM_CREATE,
    EXAM_UPDATE,
    EXAM_DELETE,
    EXAM_PUBLISH,
    EXAM_MANAGE_ALL,
    QUESTION_READ,
    QUESTION_CREATE,
    QUESTION_UPDATE,
    QUESTION_DELETE,
    TOPIC_READ,
    TOPIC_MANAGE,
    QUESTION_COMMENT_READ,
    QUESTION_COMMENT_CREATE,
    QUESTION_COMMENT_MODERATE,
    OCR_RUN,
    FILE_UPLOAD,
    FILE_READ,
    FILE_DELETE,
    FILE_MANAGE_ALL
}

package com.edu.exam.storage.entity;

/**
 * Vòng đời trạng thái của bản ghi tệp tin trên hệ thống.
 */
public enum FileStatus {
    PENDING_UPLOAD,
    ACTIVE,
    DELETED
}

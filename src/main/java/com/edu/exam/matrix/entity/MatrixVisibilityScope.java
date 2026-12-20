package com.edu.exam.matrix.entity;

/**
 * Phạm vi quyền hiển thị khi truy vấn ứng viên câu hỏi/nhóm câu hỏi từ ngân hàng.
 */
public enum MatrixVisibilityScope {
    /** Mặc định: toàn bộ tài nguyên ACTIVE mà người dùng hiện tại được phép truy cập. */
    ALL_ACCESSIBLE,
    /** Chỉ lấy tài nguyên do chính người dùng hiện tại sở hữu. */
    OWN_ONLY,
    /** Chỉ lấy tài nguyên PUBLIC. */
    PUBLIC_ONLY
}

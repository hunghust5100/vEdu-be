package com.edu.exam.matrix.entity;

/**
 * Phân loại tường minh kiểu mục cần rút trong một ô ma trận đề thi.
 */
public enum MatrixItemKind {
    /** Chỉ chọn câu hỏi lẻ độc lập (không nằm trong bất kỳ {@code question_group_items} nào). */
    SINGLE_QUESTION,
    /** Chỉ chọn nguyên nhóm câu hỏi {@code ACTIVE} kèm toàn bộ câu con {@code ACTIVE}. */
    QUESTION_GROUP
}

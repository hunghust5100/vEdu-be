package com.edu.exam.matrix.entity;

/**
 * Chế độ khớp loại câu hỏi ({@code questionTypes}) đối với ô {@code QUESTION_GROUP}.
 */
public enum MatrixGroupMatchMode {
    /** Toàn bộ câu con trong nhóm đều thuộc tập {@code questionTypes} chỉ định. */
    ALL_CHILDREN,
    /** Có ít nhất 1 câu con trong nhóm thuộc tập {@code questionTypes} chỉ định. */
    CONTAINS_ANY
}

package com.edu.exam.matrix.entity;

/**
 * Chế độ tính/khớp mức độ nhận thức ({@code difficulty}) đối với ô {@code QUESTION_GROUP}.
 */
public enum MatrixGroupDifficultyMode {
    /** Trung bình cộng {@code difficultyLevel} của các câu con khác null, làm tròn gần nhất. */
    AVERAGE_ROUNDED,
    /** Mức độ chiếm đa số trong nhóm (hòa thì ưu tiên mức cao hơn). */
    MAJORITY_LEVEL,
    /** Mức độ cao nhất trong các câu con của nhóm. */
    MAX_LEVEL,
    /** Toàn bộ câu con đều đúng mức độ yêu cầu (không có câu con null). */
    ALL_CHILDREN,
    /** Có ít nhất 1 câu con đúng mức độ yêu cầu. */
    CONTAINS_ANY
}

package com.edu.exam.common.sequence;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Danh mục các PostgreSQL sequence cấp phát ID số tăng dần từ 1 (song song với khóa chính UUID)
 * cho Đề thi, Nhóm câu hỏi và Câu hỏi.
 */
@Getter
@RequiredArgsConstructor
public enum NumericIdSequence {

    EXAM("seq_exam_numeric_id"),
    EXAM_MATRIX("seq_exam_matrix_numeric_id"),
    QUESTION_GROUP("seq_question_group_numeric_id"),
    QUESTION("seq_question_numeric_id"),
    CLASSROOM("seq_classroom_numeric_id"),
    COURSE("seq_course_numeric_id"),
    EXAM_SESSION("seq_exam_session_numeric_id"),
    EXAM_ATTEMPT("seq_exam_attempt_numeric_id");

    private final String sequenceName;
}

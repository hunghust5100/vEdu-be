package com.edu.exam.exam.dto;

/**
 * Nguồn dữ liệu khi thêm một mục vào thành phần đề thi: chọn từ Ngân hàng Câu hỏi hoặc nhập thủ công mới inline.
 */
public enum ExamItemSourceMode {
    /** Chọn câu hỏi có sẵn từ Ngân hàng Câu hỏi theo {@code questionId}. */
    EXISTING_QUESTION,
    /** Nhập thủ công câu hỏi mới inline (tự lưu vào ngân hàng + gắn vào phần đề). */
    NEW_QUESTION,
    /** Chọn nhóm câu hỏi có sẵn từ Ngân hàng Nhóm câu hỏi theo {@code questionGroupId}. */
    EXISTING_QUESTION_GROUP,
    /** Nhập thủ công nhóm câu hỏi mới inline (tự lưu vào ngân hàng + gắn vào phần đề). */
    NEW_QUESTION_GROUP
}

package com.edu.exam.question.entity;

/**
 * 7 loại câu hỏi được hỗ trợ trong hệ thống Ngân hàng Câu hỏi và Đề thi.
 */
public enum QuestionType {
    /** Trắc nghiệm chọn 1 đáp án đúng. */
    SINGLE_CHOICE,
    /** Trắc nghiệm chọn nhiều đáp án đúng. */
    MULTIPLE_CHOICE,
    /** Câu hỏi trả lời ngắn (số hoặc chuỗi ngắn). */
    SHORT_ANSWER,
    /** Câu hỏi tự luận (có thể gồm nhiều ý nhỏ và biểu điểm). */
    ESSAY,
    /** Câu hỏi Đúng / Sai đơn (1 mệnh đề). */
    TRUE_FALSE,
    /** Câu hỏi Đúng / Sai nhiều ý (mỗi ý a, b, c, d chọn Đúng hoặc Sai riêng). */
    TRUE_FALSE_MULTI,
    /** Câu hỏi kéo thả điền khuyết (nhiều chỗ khuyết [[blank:key]], số đáp án >= số chỗ khuyết). */
    DRAG_AND_DROP
}

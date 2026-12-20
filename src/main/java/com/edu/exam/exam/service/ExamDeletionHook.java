package com.edu.exam.exam.service;

import java.util.UUID;

/**
 * Điểm mở rộng không tạo phụ thuộc vòng tròn để kiểm tra ràng buộc No-FK khi xóa mềm {@code Exam}
 * (ví dụ chặn xóa nếu đề đang được gắn trong khóa học / bài học hoặc kỳ thi).
 */
public interface ExamDeletionHook {

    void assertCanDeleteExam(UUID examId);

    void onExamDeleted(UUID examId);
}

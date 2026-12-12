package com.edu.exam.question.service;

import java.util.UUID;

/**
 * Điểm mở rộng không tạo phụ thuộc vòng tròn để kiểm tra ràng buộc No-FK khi xóa mềm {@code Question}
 * (chặn xóa nếu đang dùng trong đề PUBLISHED, và dọn liên kết trong nhóm/đề DRAFT).
 */
public interface QuestionDeletionHook {

    void assertCanDeleteQuestion(UUID questionId);

    void onQuestionDeleted(UUID questionId);
}

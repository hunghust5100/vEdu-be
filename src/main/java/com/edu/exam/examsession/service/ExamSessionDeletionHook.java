package com.edu.exam.examsession.service;

import java.util.UUID;

/**
 * Điểm mở rộng không tạo phụ thuộc vòng tròn để kiểm tra ràng buộc No-FK khi xóa mềm {@code ExamSession}.
 */
public interface ExamSessionDeletionHook {

    void assertCanDeleteExamSession(UUID examSessionId);

    void onExamSessionDeleted(UUID examSessionId);
}

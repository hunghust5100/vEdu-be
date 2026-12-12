package com.edu.exam.questiongroup.service;

import java.util.UUID;

/**
 * Điểm mở rộng No-FK để kiểm tra ràng buộc khi xóa mềm {@code QuestionGroup}
 * (chặn xóa nếu đang thuộc đề PUBLISHED, và dọn liên kết trong các đề DRAFT).
 */
public interface QuestionGroupDeletionHook {

    void assertCanDeleteQuestionGroup(UUID questionGroupId);

    void onQuestionGroupDeleted(UUID questionGroupId);
}

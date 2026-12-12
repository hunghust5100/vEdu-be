package com.edu.exam.questiongroup.service;

import com.edu.exam.question.service.QuestionDeletionHook;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Hook dọn liên kết {@code question_group_items} khi một câu hỏi bị xóa mềm (No-FK).
 */
@Component
@RequiredArgsConstructor
public class QuestionGroupQuestionDeletionHook implements QuestionDeletionHook {

    private final QuestionGroupItemRepository questionGroupItemRepository;

    @Override
    public void assertCanDeleteQuestion(UUID questionId) {
        // Kiểm tra đề thi PUBLISHED được thực hiện ở module exam (ExamQuestionDeletionHook).
    }

    @Override
    public void onQuestionDeleted(UUID questionId) {
        questionGroupItemRepository.deleteByQuestionId(questionId);
    }
}

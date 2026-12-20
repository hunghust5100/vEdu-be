package com.edu.exam.attempt.service;

import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.examsession.service.ExamSessionDeletionHook;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code ExamSession} khi đã phát sinh lượt làm bài ({@code ExamAttempt}).
 */
@Component
@RequiredArgsConstructor
public class AttemptExamSessionDeletionHook implements ExamSessionDeletionHook {

    private final ExamAttemptRepository attemptRepository;

    @Override
    public void assertCanDeleteExamSession(UUID examSessionId) {
        if (attemptRepository.existsByExamSessionIdAndDeletedAtIsNull(examSessionId)) {
            throw new AppException(
                    ErrorCode.EXAM_SESSION_IN_USE,
                    "Cannot delete exam session that already has student attempts"
            );
        }
    }

    @Override
    public void onExamSessionDeleted(UUID examSessionId) {
        // Đã chặn xóa khi đã phát sinh bài làm.
    }
}

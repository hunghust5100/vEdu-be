package com.edu.exam.attempt.service;

import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.examsession.service.ExamSessionAttemptStatsProvider;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AttemptSessionStatsProviderImpl implements ExamSessionAttemptStatsProvider {

    private final ExamAttemptRepository attemptRepository;

    @Override
    public long countStudentAttempts(UUID examSessionId, UUID studentId) {
        return attemptRepository.countByExamSessionIdAndStudentIdAndDeletedAtIsNull(examSessionId, studentId);
    }

    @Override
    public long countTotalAttempts(UUID examSessionId) {
        return attemptRepository.countByExamSessionIdAndDeletedAtIsNull(examSessionId);
    }

    @Override
    public UUID findInProgressAttemptId(UUID examSessionId, UUID studentId) {
        return attemptRepository
                .findFirstByExamSessionIdAndStudentIdAndStatusAndDeletedAtIsNullOrderByStartedAtDesc(
                        examSessionId, studentId, AttemptStatus.IN_PROGRESS
                )
                .map(com.edu.exam.common.base.BaseUuidEntity::getId)
                .orElse(null);
    }
}

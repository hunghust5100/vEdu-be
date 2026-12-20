package com.edu.exam.examsession.service;

import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionAssignee;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.security.UserPrincipal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Hợp đồng đọc chéo kỳ thi cho {@code course}, {@code attempt}, và {@code grading}.
 */
public interface ExamSessionAccessProvider {

    record ExamSessionBrief(
            UUID id,
            Long numericId,
            UUID examId,
            String title,
            UUID classroomId,
            Instant openAt,
            Instant closeAt,
            int durationMinutes,
            int maxAttempts,
            ExamSessionStatus status
    ) {
    }

    ExamSession requireNonDeletedSession(UUID sessionId);

    boolean canStudentAccessSession(ExamSession session, UUID userId);

    boolean isManager(ExamSession session, UserPrincipal actor);

    Optional<ExamSessionAssignee> findAssignee(UUID sessionId, UUID userId);

    Map<UUID, ExamSessionBrief> findBriefsByIds(Collection<UUID> sessionIds);

    List<ExamSession> findSessionsByClassroom(UUID classroomId);

    boolean verifyPasswordIfRequired(ExamSession session, String rawPassword);
}

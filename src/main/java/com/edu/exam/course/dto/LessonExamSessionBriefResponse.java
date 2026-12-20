package com.edu.exam.course.dto;

import com.edu.exam.examsession.entity.ExamSessionStatus;
import java.time.Instant;
import java.util.UUID;

public record LessonExamSessionBriefResponse(
        UUID examSessionId,
        Long numericId,
        UUID examId,
        String title,
        Instant openAt,
        Instant closeAt,
        int durationMinutes,
        int maxAttempts,
        ExamSessionStatus status
) {
}

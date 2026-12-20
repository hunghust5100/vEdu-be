package com.edu.exam.course.dto;

import com.edu.exam.course.entity.LessonProgressStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LessonProgressResponse(
        UUID lessonId,
        UUID courseId,
        UUID studentId,
        LessonProgressStatus status,
        int completionPercent,
        List<UUID> completedItemIds,
        Instant lastAccessedAt,
        Instant completedAt
) {
}

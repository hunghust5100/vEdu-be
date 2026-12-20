package com.edu.exam.course.dto;

import com.edu.exam.course.entity.LessonProgressStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LessonDetailResponse(
        UUID id,
        UUID courseId,
        UUID chapterId,
        String title,
        String summary,
        int orderIndex,
        Integer estimatedMinutes,
        LessonStatus status,
        LessonUnlockRule unlockRule,
        LessonProgressStatus progressStatus,
        int completionPercent,
        List<UUID> completedItemIds,
        List<LessonItemResponse> items,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}

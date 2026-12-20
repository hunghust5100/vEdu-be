package com.edu.exam.course.dto;

import com.edu.exam.course.entity.CourseStatus;
import java.time.Instant;
import java.util.UUID;

public record CourseSummaryResponse(
        UUID id,
        Long numericId,
        UUID classroomId,
        String title,
        String description,
        UUID coverFileId,
        String coverResolvedUrl,
        int orderIndex,
        CourseStatus status,
        UUID ownerId,
        int chapterCount,
        int lessonCount,
        int completedLessonCount,
        int progressPercent,
        Instant createdAt,
        Instant updatedAt
) {
}

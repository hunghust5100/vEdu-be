package com.edu.exam.course.dto;

import com.edu.exam.course.entity.CourseChapterStatus;
import java.time.Instant;
import java.util.UUID;

public record CourseChapterResponse(
        UUID id,
        UUID courseId,
        String title,
        String description,
        int orderIndex,
        CourseChapterStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}

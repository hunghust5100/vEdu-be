package com.edu.exam.topic.dto;

import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.TopicStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết một Topic phân tầng.
 */
public record TopicResponse(
        UUID id,
        String code,
        EducationLevel educationLevel,
        String educationLevelLabel,
        String subject,
        String name,
        UUID parentId,
        int depth,
        String fullPath,
        String description,
        int sortOrder,
        TopicStatus status,
        long questionCount,
        UUID ownerId,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}

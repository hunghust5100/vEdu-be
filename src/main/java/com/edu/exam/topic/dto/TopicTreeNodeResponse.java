package com.edu.exam.topic.dto;

import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.TopicStatus;
import java.util.List;
import java.util.UUID;

/**
 * Node cây Topic phân tầng dùng cho TreeSelect / Cascader ở giao diện.
 */
public record TopicTreeNodeResponse(
        UUID id,
        String code,
        EducationLevel educationLevel,
        String educationLevelLabel,
        String subject,
        String name,
        UUID parentId,
        int depth,
        String fullPath,
        int sortOrder,
        TopicStatus status,
        long questionCount,
        List<TopicTreeNodeResponse> children
) {
}

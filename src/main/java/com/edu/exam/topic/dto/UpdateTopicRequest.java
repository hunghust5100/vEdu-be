package com.edu.exam.topic.dto;

import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.TopicStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Yêu cầu cập nhật một Topic phân tầng (tự động cập nhật lại đường dẫn gộp cho cây con).
 */
public record UpdateTopicRequest(
        @Size(max = 140, message = "Topic code must not exceed 140 characters")
        String code,

        @NotNull(message = "Education level is required")
        EducationLevel educationLevel,

        @NotBlank(message = "Subject is required")
        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subject,

        @NotBlank(message = "Topic name is required")
        @Size(max = 150, message = "Topic name must not exceed 150 characters")
        String name,

        UUID parentId,

        @Size(max = 2000, message = "Description must not exceed 2000 characters")
        String description,

        Integer sortOrder,

        TopicStatus status
) {
}

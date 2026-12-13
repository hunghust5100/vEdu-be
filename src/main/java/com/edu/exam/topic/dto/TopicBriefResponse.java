package com.edu.exam.topic.dto;

import com.edu.exam.topic.entity.EducationLevel;
import java.util.UUID;

/**
 * Thông tin Topic rút gọn nhúng trong phản hồi Câu hỏi / Nhóm câu hỏi / Hộp thư Hỏi đáp.
 */
public record TopicBriefResponse(
        UUID id,
        String code,
        EducationLevel educationLevel,
        String educationLevelLabel,
        String subject,
        String name,
        String fullPath
) {
}

package com.edu.exam.questiongroup.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu tạo nhóm câu hỏi mới (có thể truyền sẵn danh sách câu hỏi con chọn từ ngân hàng hoặc tạo mới inline).
 */
public record CreateQuestionGroupRequest(
        @Size(max = 120, message = "Label must not exceed 120 characters")
        String label,

        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,

        @NotEmpty(message = "Group introduction must contain at least one content block")
        List<ContentBlock> introduction,

        @DecimalMin(value = "0.0", message = "Default points must be >= 0")
        BigDecimal defaultPoints,

        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "Grade must not exceed 50 characters")
        String grade,

        UUID topicId,

        List<String> tags,

        QuestionGroupStatus status,

        ContentVisibility visibility,

        SourceReference sourceMeta,

        List<@Valid GroupQuestionInput> questions
) {
}

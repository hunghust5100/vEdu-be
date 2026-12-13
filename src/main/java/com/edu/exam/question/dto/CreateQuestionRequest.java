package com.edu.exam.question.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.OcrFlags;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu tạo câu hỏi mới trong Ngân hàng Câu hỏi (hỗ trợ đủ 7 loại câu hỏi).
 */
public record CreateQuestionRequest(
        @NotNull(message = "Question type is required")
        QuestionType type,

        @NotEmpty(message = "Question content must contain at least one block")
        List<ContentBlock> content,

        QuestionPayload payload,

        QuestionAnswer answer,

        List<ContentBlock> solution,

        @DecimalMin(value = "0.0", message = "Default points must be >= 0")
        BigDecimal defaultPoints,

        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "Grade must not exceed 50 characters")
        String grade,

        QuestionDifficulty difficulty,

        UUID topicId,

        List<String> tags,

        QuestionStatus status,

        ContentVisibility visibility,

        SourceReference sourceMeta,

        OcrFlags ocrFlags
) {
}

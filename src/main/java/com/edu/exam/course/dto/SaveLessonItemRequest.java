package com.edu.exam.course.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.model.PracticeItemConfig;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record SaveLessonItemRequest(
        @NotNull(message = "itemType is required")
        LessonItemType itemType,
        @NotBlank(message = "Item title is required")
        @Size(max = 300, message = "Item title must not exceed 300 characters")
        String title,
        List<ContentBlock> contentBlocks,
        UUID fileId,
        UUID examId,
        UUID examSessionId,
        PracticeItemConfig practiceConfig,
        Boolean required
) {
}

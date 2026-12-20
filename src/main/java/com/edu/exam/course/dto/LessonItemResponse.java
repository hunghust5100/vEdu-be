package com.edu.exam.course.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.model.PracticeItemConfig;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LessonItemResponse(
        UUID id,
        UUID lessonId,
        LessonItemType itemType,
        String title,
        int orderIndex,
        List<ContentBlock> contentBlocks,
        UUID fileId,
        String fileResolvedUrl,
        UUID examId,
        LessonExamBriefResponse examBrief,
        UUID examSessionId,
        LessonExamSessionBriefResponse examSessionBrief,
        PracticeItemConfig practiceConfig,
        boolean required,
        boolean completed,
        Instant createdAt,
        Instant updatedAt
) {
}

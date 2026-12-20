package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * DTO xem trước nhóm câu hỏi kèm thống kê suy diễn về độ khó và loại câu hỏi con.
 */
public record MatrixPreviewGroupResponse(
        UUID id,
        Long numericId,
        String label,
        String title,
        String plainTextPreview,
        BigDecimal defaultPoints,
        String subject,
        String grade,
        TopicBriefResponse topic,
        List<String> tags,
        QuestionGroupStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        int childCount,
        Double averageDifficultyLevel,
        Integer computedDifficultyLevel,
        Map<Integer, Integer> difficultyDistribution,
        Set<QuestionType> questionTypes
) {
}

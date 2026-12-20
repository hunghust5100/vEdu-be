package com.edu.exam.grading.dto;

import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ClassroomGradebookResponse(
        UUID classroomId,
        List<SessionColumn> sessions,
        List<StudentGradeRow> students
) {
    public record SessionColumn(
            UUID examSessionId,
            Long numericId,
            String title,
            BigDecimal maxScore,
            ScoreAggregationPolicy scoreAggregation
    ) {
    }

    public record StudentGradeRow(
            UUID studentId,
            String username,
            String fullName,
            String email,
            Map<UUID, BigDecimal> scoresBySessionId,
            BigDecimal averagePercent
    ) {
    }
}

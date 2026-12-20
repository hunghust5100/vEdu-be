package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.model.QuestionAnswer;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CheckPracticeAnswerResponse(
        UUID questionId,
        Boolean correct,
        BigDecimal earnedScore,
        BigDecimal maxPoints,
        AnswerGradingStatus gradingStatus,
        QuestionAnswer correctAnswer,
        List<ContentBlock> solution
) {
}

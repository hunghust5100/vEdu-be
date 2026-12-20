package com.edu.exam.attempt.service;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.GradingPolicy;
import java.math.BigDecimal;
import java.util.List;

/**
 * Port đảo chiều phụ thuộc cho {@code attempt} gọi động cơ chấm tự động trong {@code grading}.
 */
public interface AttemptAutoGrader {

    record GradeItemResult(
            BigDecimal earnedScore,
            Boolean correct,
            AnswerGradingStatus gradingStatus
    ) {
    }

    record AttemptGradeSummary(
            BigDecimal autoScore,
            BigDecimal manualScore,
            BigDecimal totalScore,
            boolean hasPendingManual
    ) {
    }

    GradeItemResult gradeSingle(SnapshotQuestion question, StudentResponse response, GradingPolicy policy);

    AttemptGradeSummary gradeAttempt(ExamAttempt attempt, List<AttemptAnswer> answers, GradingPolicy policy);
}

package com.edu.exam.attempt.repository;

import com.edu.exam.attempt.entity.AttemptAnswer;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttemptAnswerRepository extends JpaRepository<AttemptAnswer, UUID> {

    interface TopicStatsProjection {
        UUID getTopicId();

        long getTotalCount();

        long getCorrectCount();
    }

    interface DifficultyStatsProjection {
        Integer getDifficultyLevel();

        long getTotalCount();

        long getCorrectCount();
    }

    interface QuestionItemAnalysisProjection {
        UUID getQuestionId();

        long getTotalCount();

        long getCorrectCount();

        long getBlankCount();

        BigDecimal getAvgScore();
    }

    Optional<AttemptAnswer> findByIdAndAttemptId(UUID id, UUID attemptId);

    Optional<AttemptAnswer> findByAttemptIdAndQuestionId(UUID attemptId, UUID questionId);

    List<AttemptAnswer> findByAttemptIdOrderByQuestionOrderAsc(UUID attemptId);

    List<AttemptAnswer> findByAttemptIdInAndQuestionId(Collection<UUID> attemptIds, UUID questionId);

    @Query("""
            SELECT ans.topicId AS topicId,
                   COUNT(ans) AS totalCount,
                   SUM(CASE WHEN ans.correct = true THEN 1 ELSE 0 END) AS correctCount
            FROM AttemptAnswer ans, ExamAttempt a
            WHERE ans.attemptId = a.id
              AND a.studentId = :studentId
              AND a.deletedAt IS NULL
              AND a.status IN (
                    com.edu.exam.attempt.entity.AttemptStatus.AUTO_GRADED,
                    com.edu.exam.attempt.entity.AttemptStatus.GRADED
              )
              AND ans.topicId IS NOT NULL
              AND ans.gradingStatus IN (
                    com.edu.exam.attempt.entity.AnswerGradingStatus.AUTO_GRADED,
                    com.edu.exam.attempt.entity.AnswerGradingStatus.MANUALLY_GRADED
              )
            GROUP BY ans.topicId
            """)
    List<TopicStatsProjection> aggregateByTopicForStudent(@Param("studentId") UUID studentId);

    @Query("""
            SELECT ans.difficultyLevel AS difficultyLevel,
                   COUNT(ans) AS totalCount,
                   SUM(CASE WHEN ans.correct = true THEN 1 ELSE 0 END) AS correctCount
            FROM AttemptAnswer ans, ExamAttempt a
            WHERE ans.attemptId = a.id
              AND a.studentId = :studentId
              AND a.deletedAt IS NULL
              AND a.status IN (
                    com.edu.exam.attempt.entity.AttemptStatus.AUTO_GRADED,
                    com.edu.exam.attempt.entity.AttemptStatus.GRADED
              )
              AND ans.difficultyLevel IS NOT NULL
              AND ans.gradingStatus IN (
                    com.edu.exam.attempt.entity.AnswerGradingStatus.AUTO_GRADED,
                    com.edu.exam.attempt.entity.AnswerGradingStatus.MANUALLY_GRADED
              )
            GROUP BY ans.difficultyLevel
            """)
    List<DifficultyStatsProjection> aggregateByDifficultyForStudent(@Param("studentId") UUID studentId);

    @Query("""
            SELECT ans.questionId AS questionId,
                   COUNT(ans) AS totalCount,
                   SUM(CASE WHEN ans.correct = true THEN 1 ELSE 0 END) AS correctCount,
                   SUM(CASE WHEN ans.responsePayload IS NULL AND ans.attachmentFileIds IS NULL THEN 1 ELSE 0 END) AS blankCount,
                   AVG(ans.finalScore) AS avgScore
            FROM AttemptAnswer ans
            WHERE ans.attemptId IN :attemptIds
            GROUP BY ans.questionId
            """)
    List<QuestionItemAnalysisProjection> aggregateItemAnalysis(@Param("attemptIds") Collection<UUID> attemptIds);
}

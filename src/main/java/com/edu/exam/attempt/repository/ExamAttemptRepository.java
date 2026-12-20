package com.edu.exam.attempt.repository;

import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, UUID> {

    Optional<ExamAttempt> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByExamSessionIdAndDeletedAtIsNull(UUID examSessionId);

    long countByExamSessionIdAndDeletedAtIsNull(UUID examSessionId);

    long countByExamSessionIdAndStudentIdAndDeletedAtIsNull(UUID examSessionId, UUID studentId);

    long countByExamIdAndModeAndStudentIdAndDeletedAtIsNull(UUID examId, AttemptMode mode, UUID studentId);

    Optional<ExamAttempt> findFirstByExamSessionIdAndStudentIdAndStatusAndDeletedAtIsNullOrderByStartedAtDesc(
            UUID examSessionId,
            UUID studentId,
            AttemptStatus status
    );

    List<ExamAttempt> findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(UUID examSessionId);

    List<ExamAttempt> findByExamSessionIdInAndDeletedAtIsNull(Collection<UUID> examSessionIds);

    List<ExamAttempt> findByStudentIdAndDeletedAtIsNullAndStatusInOrderBySubmittedAtDesc(
            UUID studentId,
            Collection<AttemptStatus> statuses,
            Pageable pageable
    );

    @Query("""
            SELECT a FROM ExamAttempt a
            WHERE a.studentId = :studentId
              AND a.deletedAt IS NULL
              AND (:mode IS NULL OR a.mode = :mode)
              AND (:examId IS NULL OR a.examId = :examId)
              AND (:examSessionId IS NULL OR a.examSessionId = :examSessionId)
              AND (:status IS NULL OR a.status = :status)
            """)
    Page<ExamAttempt> searchStudentAttempts(
            @Param("studentId") UUID studentId,
            @Param("mode") AttemptMode mode,
            @Param("examId") UUID examId,
            @Param("examSessionId") UUID examSessionId,
            @Param("status") AttemptStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT a FROM ExamAttempt a
            WHERE a.deletedAt IS NULL
              AND a.status = :status
              AND (:examSessionId IS NULL OR a.examSessionId = :examSessionId)
              AND (:classroomId IS NULL OR a.classroomId = :classroomId)
              AND (:filterSessionIds = false OR a.examSessionId IN :allowedSessionIds)
            """)
    Page<ExamAttempt> findGradingQueue(
            @Param("status") AttemptStatus status,
            @Param("examSessionId") UUID examSessionId,
            @Param("classroomId") UUID classroomId,
            @Param("filterSessionIds") boolean filterSessionIds,
            @Param("allowedSessionIds") Collection<UUID> allowedSessionIds,
            Pageable pageable
    );

    /**
     * Khóa an toàn đa instance các lượt {@code IN_PROGRESS} đã hết giờ làm bài (kèm {@code late_grace_seconds}).
     */
    @Query(
            value = """
                    SELECT a.* FROM exam_attempts a
                    LEFT JOIN exam_sessions s ON s.id = a.exam_session_id
                    WHERE a.status = 'IN_PROGRESS'
                      AND a.deleted_at IS NULL
                      AND a.expires_at IS NOT NULL
                      AND (a.expires_at + (COALESCE(s.late_grace_seconds, 0) * INTERVAL '1 second')) <= :now
                    ORDER BY a.expires_at ASC
                    LIMIT :batchSize
                    FOR UPDATE OF a SKIP LOCKED
                    """,
            nativeQuery = true
    )
    List<ExamAttempt> findExpiredInProgressForUpdate(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ExamAttempt a
            SET a.status = com.edu.exam.attempt.entity.AttemptStatus.SUBMITTED,
                a.submittedAt = :submittedAt,
                a.durationSeconds = :durationSeconds
            WHERE a.id = :id
              AND a.status = com.edu.exam.attempt.entity.AttemptStatus.IN_PROGRESS
            """)
    int markSubmittedIfInProgress(
            @Param("id") UUID id,
            @Param("submittedAt") Instant submittedAt,
            @Param("durationSeconds") int durationSeconds
    );
}

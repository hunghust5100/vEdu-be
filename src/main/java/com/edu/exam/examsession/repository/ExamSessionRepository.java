package com.edu.exam.examsession.repository;

import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ExamSessionRepository
        extends JpaRepository<ExamSession, UUID>, JpaSpecificationExecutor<ExamSession> {

    Optional<ExamSession> findByIdAndStatusNot(UUID id, ExamSessionStatus excludedStatus);

    Optional<ExamSession> findByNumericIdAndStatusNot(Long numericId, ExamSessionStatus excludedStatus);

    List<ExamSession> findAllByIdInAndStatusNot(Collection<UUID> ids, ExamSessionStatus excludedStatus);

    List<ExamSession> findByClassroomIdAndStatusNotOrderByCreatedAtDesc(
            UUID classroomId,
            ExamSessionStatus excludedStatus
    );

    boolean existsByExamIdAndStatusIn(UUID examId, Collection<ExamSessionStatus> statuses);

    boolean existsByClassroomIdAndStatus(UUID classroomId, ExamSessionStatus status);
}

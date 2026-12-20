package com.edu.exam.examsession.repository;

import com.edu.exam.examsession.entity.ExamSessionAssignee;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamSessionAssigneeRepository extends JpaRepository<ExamSessionAssignee, UUID> {

    Optional<ExamSessionAssignee> findByExamSessionIdAndUserId(UUID examSessionId, UUID userId);

    List<ExamSessionAssignee> findByExamSessionIdOrderByAssignedAtDesc(UUID examSessionId);

    List<ExamSessionAssignee> findByUserId(UUID userId);

    boolean existsByExamSessionIdAndUserId(UUID examSessionId, UUID userId);

    void deleteByExamSessionIdAndUserId(UUID examSessionId, UUID userId);
}

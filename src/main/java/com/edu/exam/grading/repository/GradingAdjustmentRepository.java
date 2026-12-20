package com.edu.exam.grading.repository;

import com.edu.exam.grading.entity.GradingAdjustment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradingAdjustmentRepository extends JpaRepository<GradingAdjustment, UUID> {

    List<GradingAdjustment> findByAttemptIdOrderByCreatedAtDesc(UUID attemptId);

    List<GradingAdjustment> findByAttemptAnswerIdOrderByCreatedAtDesc(UUID attemptAnswerId);
}

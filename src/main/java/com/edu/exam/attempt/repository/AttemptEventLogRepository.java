package com.edu.exam.attempt.repository;

import com.edu.exam.attempt.entity.AttemptEventLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttemptEventLogRepository extends JpaRepository<AttemptEventLog, UUID> {

    List<AttemptEventLog> findByAttemptIdOrderByOccurredAtAsc(UUID attemptId);
}

package com.edu.exam.exam.repository;

import com.edu.exam.exam.entity.ExamSection;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository truy vấn các thành phần {@link ExamSection} thuộc đề thi (No-FK).
 */
public interface ExamSectionRepository extends JpaRepository<ExamSection, UUID> {

    List<ExamSection> findByExamIdOrderByOrderIndexAsc(UUID examId);

    Optional<ExamSection> findByIdAndExamId(UUID id, UUID examId);

    List<ExamSection> findAllByIdIn(Collection<UUID> ids);

    void deleteByExamId(UUID examId);
}

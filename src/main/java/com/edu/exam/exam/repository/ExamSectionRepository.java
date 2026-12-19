package com.edu.exam.exam.repository;

import com.edu.exam.exam.entity.ExamSection;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository truy vấn các thành phần {@link ExamSection} thuộc đề thi (No-FK).
 */
public interface ExamSectionRepository extends JpaRepository<ExamSection, UUID> {

    List<ExamSection> findByExamIdOrderByOrderIndexAsc(UUID examId);

    Optional<ExamSection> findByIdAndExamId(UUID id, UUID examId);

    List<ExamSection> findAllByIdIn(Collection<UUID> ids);

    @Query("SELECT s.examId, COUNT(s) FROM ExamSection s WHERE s.examId IN :examIds GROUP BY s.examId")
    List<Object[]> countByExamIdIn(@Param("examIds") Collection<UUID> examIds);

    void deleteByExamId(UUID examId);
}

package com.edu.exam.exam.repository;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn Đề thi {@link Exam} theo UUID, {@code numericId} và lọc động.
 */
public interface ExamRepository
        extends JpaRepository<Exam, UUID>, JpaSpecificationExecutor<Exam> {

    Optional<Exam> findByIdAndStatusNot(UUID id, ExamStatus excludedStatus);

    Optional<Exam> findByNumericIdAndStatusNot(Long numericId, ExamStatus excludedStatus);

    List<Exam> findAllByIdIn(Collection<UUID> ids);

    boolean existsByIdInAndStatus(Collection<UUID> ids, ExamStatus status);

    boolean existsByIdInAndStatusAndVisibility(
            Collection<UUID> ids,
            ExamStatus status,
            ContentVisibility visibility
    );
}

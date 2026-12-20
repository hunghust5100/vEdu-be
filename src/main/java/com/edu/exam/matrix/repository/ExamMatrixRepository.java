package com.edu.exam.matrix.repository;

import com.edu.exam.matrix.entity.ExamMatrix;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ExamMatrixRepository extends JpaRepository<ExamMatrix, UUID>, JpaSpecificationExecutor<ExamMatrix> {

    Optional<ExamMatrix> findByIdAndStatusNot(UUID id, ExamMatrixStatus status);

    Optional<ExamMatrix> findByNumericIdAndStatusNot(Long numericId, ExamMatrixStatus status);
}

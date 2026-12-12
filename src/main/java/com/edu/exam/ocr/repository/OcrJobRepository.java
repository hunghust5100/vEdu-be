package com.edu.exam.ocr.repository;

import com.edu.exam.ocr.entity.OcrJob;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn lịch sử tác vụ OCR {@link OcrJob} theo UUID nội bộ hoặc {@code aiJobId}.
 */
public interface OcrJobRepository
        extends JpaRepository<OcrJob, UUID>, JpaSpecificationExecutor<OcrJob> {

    Optional<OcrJob> findByIdAndDeletedAtIsNull(UUID id);

    Optional<OcrJob> findByAiJobIdAndDeletedAtIsNull(UUID aiJobId);
}

package com.edu.exam.ocr.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Thực thể theo dõi vòng đời tác vụ OCR gửi sang {@code ai-service}, lưu kết quả thô JSONB,
 * thống kê token/chi phí và tham chiếu logic (No-FK) tới tệp PDF nguồn và đề thi đã import.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "ocr_jobs",
        indexes = {
                @Index(name = "idx_ocr_jobs_ai_job_id", columnList = "ai_job_id"),
                @Index(name = "idx_ocr_jobs_owner_id", columnList = "owner_id"),
                @Index(name = "idx_ocr_jobs_status", columnList = "status"),
                @Index(name = "idx_ocr_jobs_source_file_id", columnList = "source_file_id"),
                @Index(name = "idx_ocr_jobs_imported_exam_id", columnList = "imported_exam_id")
        }
)
public class OcrJob extends BaseUuidEntity {

    @Column(name = "ai_job_id")
    private UUID aiJobId;

    @Column(name = "source_file_id", nullable = false)
    private UUID sourceFileId;

    @Column(name = "source_filename", length = 255)
    private String sourceFilename;

    @Builder.Default
    @Column(name = "service_code", nullable = false, length = 50)
    private String serviceCode = "ocr";

    @Column(name = "config_code", length = 64)
    private String configCode;

    @Column(name = "pipeline_type", length = 64)
    private String pipelineType;

    @Column(name = "model", length = 128)
    private String model;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private OcrJobStatus status = OcrJobStatus.QUEUED;

    @Builder.Default
    @Column(name = "auto_import", nullable = false)
    private boolean autoImport = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_output", columnDefinition = "jsonb")
    private Map<String, Object> rawOutput;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "schema_errors", columnDefinition = "jsonb")
    private List<String> schemaErrors;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "usage_meta", columnDefinition = "jsonb")
    private Map<String, Object> usageMeta;

    @Builder.Default
    @Column(name = "input_tokens", nullable = false)
    private int inputTokens = 0;

    @Builder.Default
    @Column(name = "output_tokens", nullable = false)
    private int outputTokens = 0;

    @Builder.Default
    @Column(name = "cached_tokens", nullable = false)
    private int cachedTokens = 0;

    @Builder.Default
    @Column(name = "credits", nullable = false, precision = 14, scale = 6)
    private BigDecimal credits = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "cost_usd", nullable = false, precision = 14, scale = 6)
    private BigDecimal costUsd = BigDecimal.ZERO;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "imported_exam_id")
    private UUID importedExamId;

    @Column(name = "imported_at")
    private Instant importedAt;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}

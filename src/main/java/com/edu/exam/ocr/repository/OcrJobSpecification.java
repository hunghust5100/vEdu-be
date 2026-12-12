package com.edu.exam.ocr.repository;

import com.edu.exam.ocr.entity.OcrJob;
import com.edu.exam.ocr.entity.OcrJobStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho danh sách tác vụ OCR {@link OcrJob}.
 */
public final class OcrJobSpecification {

    private OcrJobSpecification() {
    }

    public static Specification<OcrJob> withFilters(
            String keyword,
            OcrJobStatus status,
            UUID sourceFileId,
            Boolean imported,
            UUID ownerId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + escapeLike(keyword.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("sourceFilename")), pattern, '\\'),
                        cb.like(cb.lower(root.get("model")), pattern, '\\'),
                        cb.like(cb.lower(root.get("pipelineType")), pattern, '\\')
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (sourceFileId != null) {
                predicates.add(cb.equal(root.get("sourceFileId"), sourceFileId));
            }
            if (imported != null) {
                if (imported) {
                    predicates.add(cb.isNotNull(root.get("importedExamId")));
                } else {
                    predicates.add(cb.isNull(root.get("importedExamId")));
                }
            }
            if (ownerId != null) {
                predicates.add(cb.equal(root.get("ownerId"), ownerId));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

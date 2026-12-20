package com.edu.exam.matrix.repository;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.ExamMatrix;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho danh sách mẫu ma trận đề thi (khớp LIKE title/description, numericId, môn, lớp,
 * loại đề, trạng thái và quyền truy cập).
 */
public final class ExamMatrixSpecification {

    private ExamMatrixSpecification() {
    }

    public static Specification<ExamMatrix> withFilters(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            ExamMatrixStatus status,
            ContentVisibility visibility,
            UUID ownerId,
            UUID viewerId,
            boolean canManageAll
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.isBlank()) {
                String trimmed = keyword.trim();
                String pattern = "%" + escapeLike(trimmed.toLowerCase(Locale.ROOT)) + "%";
                Predicate textMatch = cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')
                );
                Long parsedNumber = tryParsePositiveLong(trimmed);
                if (parsedNumber != null) {
                    predicates.add(cb.or(textMatch, cb.equal(root.get("numericId"), parsedNumber)));
                } else {
                    predicates.add(textMatch);
                }
            }

            if (numericId != null) {
                predicates.add(cb.equal(root.get("numericId"), numericId));
            }
            if (subject != null && !subject.isBlank()) {
                String pattern = "%" + escapeLike(subject.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("subject")), pattern, '\\'));
            }
            if (grade != null && !grade.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("grade")), grade.trim().toLowerCase(Locale.ROOT)));
            }
            if (examType != null && !examType.isBlank()) {
                String pattern = "%" + escapeLike(examType.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("examType")), pattern, '\\'));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(cb.notEqual(root.get("status"), ExamMatrixStatus.DELETED));
            }

            if (visibility != null) {
                predicates.add(cb.equal(root.get("visibility"), visibility));
            }

            if (canManageAll) {
                if (ownerId != null) {
                    predicates.add(cb.equal(root.get("ownerId"), ownerId));
                }
            } else {
                Predicate ownOrPublic = cb.or(
                        cb.equal(root.get("ownerId"), viewerId),
                        cb.equal(root.get("visibility"), ContentVisibility.PUBLIC)
                );
                predicates.add(ownOrPublic);
                if (ownerId != null) {
                    predicates.add(cb.equal(root.get("ownerId"), ownerId));
                }
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Long tryParsePositiveLong(String value) {
        String digits = value.startsWith("#") ? value.substring(1) : value;
        try {
            long parsed = Long.parseLong(digits);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

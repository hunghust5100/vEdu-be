package com.edu.exam.exam.repository;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho danh sách Đề thi (tìm kiếm LIKE, khớp nhanh {@code numericId}, môn, lớp, mã đề, năm học, trạng thái).
 */
public final class ExamSpecification {

    private ExamSpecification() {
    }

    public static Specification<Exam> withFilters(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            String examCode,
            String schoolYear,
            ExamStatus status,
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
                        cb.like(cb.lower(root.get("examCode")), pattern, '\\'),
                        cb.like(cb.lower(root.get("organization")), pattern, '\\')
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
            if (examCode != null && !examCode.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("examCode")), examCode.trim().toLowerCase(Locale.ROOT)));
            }
            if (schoolYear != null && !schoolYear.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("schoolYear")), schoolYear.trim().toLowerCase(Locale.ROOT)));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(cb.notEqual(root.get("status"), ExamStatus.DELETED));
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

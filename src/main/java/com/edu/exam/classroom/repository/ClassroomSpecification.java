package com.edu.exam.classroom.repository;

import com.edu.exam.classroom.entity.Classroom;
import com.edu.exam.classroom.entity.ClassroomStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động (JPA Specification) cho tìm kiếm và phân trang lớp học.
 */
public final class ClassroomSpecification {

    private ClassroomSpecification() {
    }

    public static Specification<Classroom> filter(
            String keyword,
            String subject,
            String grade,
            String schoolYear,
            ClassroomStatus status,
            UUID ownerId,
            Collection<UUID> restrictToIds
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.notEqual(root.get("status"), ClassroomStatus.DELETED));

            if (restrictToIds != null) {
                if (restrictToIds.isEmpty()) {
                    return cb.disjunction();
                }
                predicates.add(root.get("id").in(restrictToIds));
            }

            if (keyword != null && !keyword.isBlank()) {
                String trimmed = keyword.trim();
                String pattern = "%" + escapeLike(trimmed.toLowerCase(Locale.ROOT)) + "%";
                Predicate byName = cb.like(cb.lower(root.get("name")), pattern, '\\');
                Predicate byCode = cb.like(cb.lower(root.get("code")), pattern, '\\');
                Predicate bySubject = cb.like(cb.lower(root.get("subject")), pattern, '\\');
                Predicate textMatch = cb.or(byName, byCode, bySubject);
                Long parsedNumber = tryParsePositiveLong(trimmed);
                if (parsedNumber != null) {
                    predicates.add(cb.or(textMatch, cb.equal(root.get("numericId"), parsedNumber)));
                } else {
                    predicates.add(textMatch);
                }
            }

            if (subject != null && !subject.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("subject")), subject.trim().toLowerCase(Locale.ROOT)));
            }
            if (grade != null && !grade.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("grade")), grade.trim().toLowerCase(Locale.ROOT)));
            }
            if (schoolYear != null && !schoolYear.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("schoolYear")), schoolYear.trim().toLowerCase(Locale.ROOT)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (ownerId != null) {
                predicates.add(cb.equal(root.get("ownerId"), ownerId));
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

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

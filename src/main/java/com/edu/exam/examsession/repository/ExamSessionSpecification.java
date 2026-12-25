package com.edu.exam.examsession.repository;

import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class ExamSessionSpecification {

    private ExamSessionSpecification() {
    }

    public static Specification<ExamSession> filter(
            String keyword,
            ExamSessionScopeType scopeType,
            UUID classroomId,
            UUID courseId,
            UUID lessonId,
            UUID examId,
            ExamSessionStatus status,
            UUID ownerId,
            boolean restrictForStudent,
            Collection<UUID> studentClassroomIds,
            Collection<UUID> assignedSessionIds
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.notEqual(root.get("status"), ExamSessionStatus.DELETED));

            if (restrictForStudent) {
                predicates.add(root.get("status").in(ExamSessionStatus.PUBLISHED, ExamSessionStatus.CLOSED));
                List<Predicate> accessOr = new ArrayList<>();
                accessOr.add(cb.equal(root.get("scopeType"), ExamSessionScopeType.PUBLIC));
                if (studentClassroomIds != null && !studentClassroomIds.isEmpty()) {
                    accessOr.add(cb.and(
                            root.get("scopeType").in(
                                    ExamSessionScopeType.CLASSROOM,
                                    ExamSessionScopeType.COURSE,
                                    ExamSessionScopeType.LESSON
                            ),
                            root.get("classroomId").in(studentClassroomIds)
                    ));
                }
                if (assignedSessionIds != null && !assignedSessionIds.isEmpty()) {
                    accessOr.add(root.get("id").in(assignedSessionIds));
                }
                predicates.add(cb.or(accessOr.toArray(Predicate[]::new)));
            }

            if (keyword != null && !keyword.isBlank()) {
                String trimmed = keyword.trim();
                String pattern = "%" + escapeLike(trimmed.toLowerCase(Locale.ROOT)) + "%";
                Predicate textMatch = cb.like(cb.lower(root.get("title")), pattern, '\\');
                Long parsedNumber = tryParsePositiveLong(trimmed);
                if (parsedNumber != null) {
                    predicates.add(cb.or(textMatch, cb.equal(root.get("numericId"), parsedNumber)));
                } else {
                    predicates.add(textMatch);
                }
            }
            if (scopeType != null) {
                predicates.add(cb.equal(root.get("scopeType"), scopeType));
            }
            if (classroomId != null) {
                predicates.add(cb.equal(root.get("classroomId"), classroomId));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("courseId"), courseId));
            }
            if (lessonId != null) {
                predicates.add(cb.equal(root.get("lessonId"), lessonId));
            }
            if (examId != null) {
                predicates.add(cb.equal(root.get("examId"), examId));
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

package com.edu.exam.question.repository;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaExpression;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho Ngân hàng Câu hỏi (hỗ trợ tìm kiếm LIKE, khớp nhanh {@code numericId}, lọc tag và {@code excludeIds}).
 */
public final class QuestionSpecification {

    private QuestionSpecification() {
    }

    public static Specification<Question> withFilters(
            String keyword,
            Long numericId,
            QuestionType type,
            String subject,
            String grade,
            QuestionDifficulty difficulty,
            Collection<UUID> topicIds,
            QuestionStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            UUID viewerId,
            boolean canManageAll,
            Collection<UUID> excludeIds
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.isBlank()) {
                String trimmed = keyword.trim();
                String pattern = "%" + escapeLike(trimmed.toLowerCase(Locale.ROOT)) + "%";
                Predicate textMatch = cb.or(
                        cb.like(cb.lower(root.get("plainText")), pattern, '\\'),
                        cb.like(cb.lower(root.get("subject")), pattern, '\\')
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
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (subject != null && !subject.isBlank()) {
                String pattern = "%" + escapeLike(subject.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("subject")), pattern, '\\'));
            }
            if (grade != null && !grade.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("grade")), grade.trim().toLowerCase(Locale.ROOT)));
            }
            if (difficulty != null) {
                predicates.add(cb.equal(root.get("difficulty"), difficulty));
            }
            if (topicIds != null) {
                if (topicIds.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("topicId").in(topicIds));
                }
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(cb.notEqual(root.get("status"), QuestionStatus.DELETED));
            }

            if (visibility != null) {
                predicates.add(cb.equal(root.get("visibility"), visibility));
            }

            if (tag != null && !tag.isBlank()) {
                String tagPattern = "%\"" + escapeLike(tag.trim().toLowerCase(Locale.ROOT)) + "\"%";
                predicates.add(cb.like(
                        cb.lower(((HibernateCriteriaBuilder) cb).cast((JpaExpression<?>) root.get("tags"), String.class)),
                        tagPattern,
                        '\\'
                ));
            }

            if (canManageAll) {
                if (ownerId != null) {
                    predicates.add(cb.equal(root.get("ownerId"), ownerId));
                }
            } else {
                // Người dùng thường thấy câu hỏi của mình hoặc câu hỏi PUBLIC trong ngân hàng
                Predicate ownOrPublic = cb.or(
                        cb.equal(root.get("ownerId"), viewerId),
                        cb.equal(root.get("visibility"), ContentVisibility.PUBLIC)
                );
                predicates.add(ownOrPublic);
                if (ownerId != null) {
                    predicates.add(cb.equal(root.get("ownerId"), ownerId));
                }
            }

            if (excludeIds != null && !excludeIds.isEmpty()) {
                predicates.add(cb.not(root.get("id").in(excludeIds)));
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

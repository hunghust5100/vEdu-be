package com.edu.exam.topic.repository;

import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.entity.TopicStatus;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho danh mục Topic phân tầng.
 */
public final class TopicSpecification {

    private TopicSpecification() {
    }

    public static Specification<Topic> withFilters(
            String keyword,
            EducationLevel educationLevel,
            String subject,
            UUID parentId,
            Boolean rootOnly,
            TopicStatus status
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + escapeLike(keyword.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("fullPath")), pattern, '\\'),
                        cb.like(cb.lower(root.get("subject")), pattern, '\\'),
                        cb.like(cb.lower(root.get("code")), pattern, '\\')
                ));
            }

            if (educationLevel != null) {
                predicates.add(cb.equal(root.get("educationLevel"), educationLevel));
            }

            if (subject != null && !subject.isBlank()) {
                String pattern = "%" + escapeLike(subject.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("subject")), pattern, '\\'));
            }

            if (parentId != null) {
                predicates.add(cb.equal(root.get("parentId"), parentId));
            } else if (Boolean.TRUE.equals(rootOnly)) {
                predicates.add(cb.isNull(root.get("parentId")));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(cb.notEqual(root.get("status"), TopicStatus.DELETED));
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

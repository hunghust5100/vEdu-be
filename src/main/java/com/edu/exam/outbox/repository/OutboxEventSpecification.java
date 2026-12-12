package com.edu.exam.outbox.repository;

import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho API quản trị Transactional Outbox.
 */
public final class OutboxEventSpecification {

    private OutboxEventSpecification() {
    }

    public static Specification<OutboxEvent> withFilters(
            OutboxEventStatus status,
            OutboxEventType eventType,
            String aggregateType,
            UUID aggregateId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (eventType != null) {
                predicates.add(cb.equal(root.get("eventType"), eventType));
            }
            if (aggregateType != null && !aggregateType.isBlank()) {
                predicates.add(cb.equal(root.get("aggregateType"), aggregateType.trim()));
            }
            if (aggregateId != null) {
                predicates.add(cb.equal(root.get("aggregateId"), aggregateId));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}

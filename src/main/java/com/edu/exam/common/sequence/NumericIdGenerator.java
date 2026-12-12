package com.edu.exam.common.sequence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cấp phát ID số tăng dần từ 1 an toàn đồng thời từ PostgreSQL sequence cho từng nhóm thực thể.
 */
@Component
@RequiredArgsConstructor
public class NumericIdGenerator {

    private final JdbcTemplate jdbcTemplate;

    public long nextId(NumericIdSequence sequence) {
        Long value = jdbcTemplate.queryForObject(
                "SELECT nextval('" + sequence.getSequenceName() + "')",
                Long.class
        );
        if (value == null) {
            throw new IllegalStateException(
                    "Failed to allocate next numeric ID from sequence " + sequence.getSequenceName()
            );
        }
        return value;
    }
}

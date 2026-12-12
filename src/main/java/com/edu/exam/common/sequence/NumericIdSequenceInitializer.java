package com.edu.exam.common.sequence;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Tự động khởi tạo các PostgreSQL sequence cấp phát {@code numeric_id} (bắt đầu từ 1) khi ứng dụng khởi động.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NumericIdSequenceInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        for (NumericIdSequence sequence : NumericIdSequence.values()) {
            jdbcTemplate.execute(
                    "CREATE SEQUENCE IF NOT EXISTS " + sequence.getSequenceName() + " START WITH 1 INCREMENT BY 1"
            );
            log.debug("Verified PostgreSQL sequence '{}'", sequence.getSequenceName());
        }
        // Gỡ bỏ check constraint enum cũ do Hibernate ddl-auto: update không tự cập nhật khi thêm FileCategory mới
        jdbcTemplate.execute("ALTER TABLE IF EXISTS stored_files DROP CONSTRAINT IF EXISTS stored_files_category_check");
    }
}

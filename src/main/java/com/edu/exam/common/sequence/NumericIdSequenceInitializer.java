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
        // Gỡ bỏ check constraint enum cũ do Hibernate ddl-auto: update không tự cập nhật khi thêm enum mới
        jdbcTemplate.execute("ALTER TABLE IF EXISTS stored_files DROP CONSTRAINT IF EXISTS stored_files_category_check");
        jdbcTemplate.execute("ALTER TABLE IF EXISTS questions DROP CONSTRAINT IF EXISTS questions_difficulty_check");

        // Backfill difficulty_level cho các câu hỏi hiện có chưa có giá trị số học (1..4)
        try {
            Integer hasCol = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'questions' AND column_name = 'difficulty_level'",
                    Integer.class
            );
            if (hasCol != null && hasCol > 0) {
                int updated = jdbcTemplate.update("""
                        UPDATE questions SET difficulty_level = CASE difficulty
                            WHEN 'RECOGNITION' THEN 1
                            WHEN 'COMPREHENSION' THEN 2
                            WHEN 'APPLICATION' THEN 3
                            WHEN 'HIGH_APPLICATION' THEN 4
                            ELSE NULL END
                        WHERE difficulty IS NOT NULL AND difficulty_level IS NULL
                        """);
                if (updated > 0) {
                    log.info("Backfilled difficulty_level for {} existing questions", updated);
                }
            }
        } catch (RuntimeException ex) {
            log.debug("Skipped difficulty_level backfill: {}", ex.getMessage());
        }
    }
}

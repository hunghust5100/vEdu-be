package com.edu.exam.storage.service;

import com.edu.exam.storage.entity.FileCategory;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Sinh tên tệp lưu trữ và đường dẫn object key an toàn trên S3 theo cấu trúc {prefix}/{yyyy}/{MM}/{uuid}.{ext}.
 */
@Component
public class ObjectKeyGenerator {

    private final Clock clock;

    public ObjectKeyGenerator() {
        this(Clock.systemUTC());
    }

    ObjectKeyGenerator(Clock clock) {
        this.clock = clock;
    }

    public record GeneratedObjectKey(String storedFilename, String objectKey) {
    }

    public GeneratedObjectKey generate(FileCategory category, String extension) {
        String normalizedExt = extension.trim().toLowerCase(Locale.ROOT);
        String storedFilename = UUID.randomUUID() + "." + normalizedExt;
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC);
        String objectKey = String.format(
                "%s/%04d/%02d/%s",
                category.getKeyPrefix(),
                now.getYear(),
                now.getMonthValue(),
                storedFilename
        );
        return new GeneratedObjectKey(storedFilename, objectKey);
    }
}

package com.edu.exam.storage.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.service.ObjectKeyGenerator.GeneratedObjectKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ObjectKeyGeneratorTest {

    @Test
    void generate_producesExpectedPrefixYearMonthUuidAndExtension() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-12T15:00:00Z"), ZoneOffset.UTC);
        ObjectKeyGenerator generator = new ObjectKeyGenerator(fixedClock);

        GeneratedObjectKey first = generator.generate(FileCategory.EXAM_DOCUMENT, "PDF");
        GeneratedObjectKey second = generator.generate(FileCategory.EXAM_DOCUMENT, "pdf");

        assertThat(first.storedFilename()).endsWith(".pdf");
        assertThat(first.objectKey()).startsWith("exam-documents/2026/12/");
        assertThat(first.objectKey()).endsWith("/" + first.storedFilename());
        assertThat(first.objectKey()).isNotEqualTo(second.objectKey());
    }
}

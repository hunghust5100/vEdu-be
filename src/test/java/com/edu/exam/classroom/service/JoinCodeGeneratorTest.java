package com.edu.exam.classroom.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class JoinCodeGeneratorTest {

    private final JoinCodeGenerator generator = new JoinCodeGenerator();

    @Test
    void generateRaw_returnsEightCharReadableUppercaseCode() {
        String code = generator.generateRaw();
        assertThat(code).hasSize(8);
        assertThat(code).matches("[A-HJ-NP-Z2-9]{8}");
    }

    @Test
    void generateUnique_retriesWhenCollisionOccurs() {
        AtomicInteger calls = new AtomicInteger(0);
        String code = generator.generateUnique(candidate -> calls.incrementAndGet() < 3);
        assertThat(code).hasSize(8);
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void generateUnique_throwsAfterMaxAttempts() {
        assertThatThrownBy(() -> generator.generateUnique(candidate -> true))
                .isInstanceOf(IllegalStateException.class);
    }
}

package com.edu.exam.common.sequence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class NumericIdGeneratorTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void nextId_queriesCorrespondingSequence() {
        NumericIdGenerator generator = new NumericIdGenerator(jdbcTemplate);
        when(jdbcTemplate.queryForObject("SELECT nextval('seq_question_numeric_id')", Long.class))
                .thenReturn(42L);

        assertThat(generator.nextId(NumericIdSequence.QUESTION)).isEqualTo(42L);
    }
}

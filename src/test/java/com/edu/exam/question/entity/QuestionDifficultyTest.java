package com.edu.exam.question.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class QuestionDifficultyTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private record DifficultyHolder(QuestionDifficulty difficulty) {
    }

    @Test
    void levelsAndLabels_mapOneThroughFour() {
        assertThat(QuestionDifficulty.fromLevel(1)).isEqualTo(QuestionDifficulty.RECOGNITION);
        assertThat(QuestionDifficulty.RECOGNITION.getLevel()).isEqualTo(1);
        assertThat(QuestionDifficulty.RECOGNITION.getLabel()).isEqualTo("Mức độ 1 - Nhận biết");

        assertThat(QuestionDifficulty.fromLevel(2)).isEqualTo(QuestionDifficulty.COMPREHENSION);
        assertThat(QuestionDifficulty.fromLevel(3)).isEqualTo(QuestionDifficulty.APPLICATION);
        assertThat(QuestionDifficulty.fromLevel(4)).isEqualTo(QuestionDifficulty.HIGH_APPLICATION);
        assertThat(QuestionDifficulty.HIGH_APPLICATION.getLabel()).isEqualTo("Mức độ 4 - Vận dụng cao");

        assertThatThrownBy(() -> QuestionDifficulty.fromLevel(5))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void jacksonDeserialization_supportsEnumNameLevelStringAndInteger() {
        assertThat(jsonMapper.readValue("{\"difficulty\":\"RECOGNITION\"}", DifficultyHolder.class).difficulty())
                .isEqualTo(QuestionDifficulty.RECOGNITION);
        assertThat(jsonMapper.readValue("{\"difficulty\":\"LEVEL_2\"}", DifficultyHolder.class).difficulty())
                .isEqualTo(QuestionDifficulty.COMPREHENSION);
        assertThat(jsonMapper.readValue("{\"difficulty\":\"3\"}", DifficultyHolder.class).difficulty())
                .isEqualTo(QuestionDifficulty.APPLICATION);
        assertThat(jsonMapper.readValue("{\"difficulty\":4}", DifficultyHolder.class).difficulty())
                .isEqualTo(QuestionDifficulty.HIGH_APPLICATION);

        // Serialization remains enum constant name for backward compatibility
        assertThat(jsonMapper.writeValueAsString(new DifficultyHolder(QuestionDifficulty.HIGH_APPLICATION)))
                .isEqualTo("{\"difficulty\":\"HIGH_APPLICATION\"}");
    }
}

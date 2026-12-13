package com.edu.exam.question.entity;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Mức độ nhận thức / độ khó của câu hỏi từ Mức độ 1 đến Mức độ 4:
 * 1 = Nhận biết ({@code RECOGNITION}), 2 = Thông hiểu ({@code COMPREHENSION}),
 * 3 = Vận dụng ({@code APPLICATION}), 4 = Vận dụng cao ({@code HIGH_APPLICATION}).
 */
@Getter
@RequiredArgsConstructor
public enum QuestionDifficulty {
    RECOGNITION(1, "Mức độ 1 - Nhận biết"),
    COMPREHENSION(2, "Mức độ 2 - Thông hiểu"),
    APPLICATION(3, "Mức độ 3 - Vận dụng"),
    HIGH_APPLICATION(4, "Mức độ 4 - Vận dụng cao");

    private final int level;
    private final String label;

    public static QuestionDifficulty fromLevel(int level) {
        return switch (level) {
            case 1 -> RECOGNITION;
            case 2 -> COMPREHENSION;
            case 3 -> APPLICATION;
            case 4 -> HIGH_APPLICATION;
            default -> throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Difficulty level must be between 1 and 4 (got: " + level + ")"
            );
        };
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static QuestionDifficulty fromJson(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number n) {
            double d = n.doubleValue();
            if (d != Math.rint(d)) {
                throw new IllegalArgumentException("Difficulty level must be an integer between 1 and 4: " + raw);
            }
            return fromLevel(n.intValue());
        }
        if (raw instanceof String s) {
            String normalized = s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            if (normalized.isEmpty()) {
                return null;
            }
            return switch (normalized) {
                case "1", "LEVEL_1", "MUC_DO_1", "MỨC_ĐỘ_1", "RECOGNITION" -> RECOGNITION;
                case "2", "LEVEL_2", "MUC_DO_2", "MỨC_ĐỘ_2", "COMPREHENSION" -> COMPREHENSION;
                case "3", "LEVEL_3", "MUC_DO_3", "MỨC_ĐỘ_3", "APPLICATION" -> APPLICATION;
                case "4", "LEVEL_4", "MUC_DO_4", "MỨC_ĐỘ_4", "HIGH_APPLICATION" -> HIGH_APPLICATION;
                default -> throw new IllegalArgumentException("Unsupported difficulty value: " + raw);
            };
        }
        throw new IllegalArgumentException("Unsupported difficulty value: " + raw);
    }
}

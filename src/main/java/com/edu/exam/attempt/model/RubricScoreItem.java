package com.edu.exam.attempt.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RubricScoreItem(
        int rubricIndex,
        BigDecimal awardedPoints,
        String comment
) {
}

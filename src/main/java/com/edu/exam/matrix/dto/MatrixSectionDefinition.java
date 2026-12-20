package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentBlock;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Định nghĩa một phần thi (section) trong ma trận đề thi.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatrixSectionDefinition(
        @Size(max = 120, message = "Section label must not exceed 120 characters")
        String label,

        @Size(max = 255, message = "Section title must not exceed 255 characters")
        String title,

        List<ContentBlock> introduction,

        @DecimalMin(value = "0.00", message = "Section points must not be negative")
        BigDecimal points,

        Boolean shuffleItems,

        Boolean sortByDifficulty,

        Boolean resetDisplayNumber,

        @NotEmpty(message = "Section must contain at least one matrix cell")
        @Valid
        List<MatrixCellDefinition> cells
) {
    public boolean effectiveShuffleItems() {
        return Boolean.TRUE.equals(shuffleItems);
    }

    public boolean effectiveSortByDifficulty() {
        return Boolean.TRUE.equals(sortByDifficulty);
    }

    public boolean effectiveResetDisplayNumber() {
        return Boolean.TRUE.equals(resetDisplayNumber);
    }
}

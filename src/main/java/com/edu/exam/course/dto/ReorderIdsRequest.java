package com.edu.exam.course.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;

public record ReorderIdsRequest(
        @NotEmpty(message = "orderedIds must not be empty")
        List<UUID> orderedIds
) {
}

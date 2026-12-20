package com.edu.exam.course.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CloneCourseRequest(
        @NotNull(message = "targetClassroomId is required")
        UUID targetClassroomId,
        @Size(max = 300, message = "newTitle must not exceed 300 characters")
        String newTitle,
        Boolean copyPublishedStatus
) {
}

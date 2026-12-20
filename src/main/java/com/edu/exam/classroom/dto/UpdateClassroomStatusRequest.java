package com.edu.exam.classroom.dto;

import com.edu.exam.classroom.entity.ClassroomStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateClassroomStatusRequest(
        @NotNull(message = "status is required")
        ClassroomStatus status
) {
}

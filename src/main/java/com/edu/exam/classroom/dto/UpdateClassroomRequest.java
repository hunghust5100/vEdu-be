package com.edu.exam.classroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UpdateClassroomRequest(
        @NotBlank(message = "Classroom name is required")
        @Size(max = 255, message = "Classroom name must not exceed 255 characters")
        String name,
        @Size(max = 60, message = "Classroom code must not exceed 60 characters")
        String code,
        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subject,
        @Size(max = 50, message = "Grade must not exceed 50 characters")
        String grade,
        @Size(max = 50, message = "School year must not exceed 50 characters")
        String schoolYear,
        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,
        UUID coverFileId,
        Boolean joinCodeEnabled,
        Boolean approvalRequired,
        @Min(value = 1, message = "maxStudents must be at least 1")
        @Max(value = 5000, message = "maxStudents must not exceed 5000")
        Integer maxStudents
) {
}

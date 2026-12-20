package com.edu.exam.course.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CourseProgressOverviewResponse(
        UUID courseId,
        int totalPublishedLessons,
        int totalActiveStudents,
        double averageProgressPercent,
        List<StudentCourseProgressResponse> students
) {
    public record StudentCourseProgressResponse(
            UUID studentId,
            String username,
            String fullName,
            String email,
            int completedLessons,
            int totalPublishedLessons,
            int averagePercent,
            Instant lastAccessedAt
    ) {
    }
}

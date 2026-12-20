package com.edu.exam.course.dto;

import com.edu.exam.course.entity.CourseChapterStatus;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.LessonProgressStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CourseDetailResponse(
        UUID id,
        Long numericId,
        UUID classroomId,
        String title,
        String description,
        UUID coverFileId,
        String coverResolvedUrl,
        int orderIndex,
        CourseStatus status,
        UUID ownerId,
        Long version,
        int totalLessons,
        int completedLessons,
        int progressPercent,
        List<ChapterWithLessonsResponse> chapters,
        Instant createdAt,
        Instant updatedAt
) {
    public record ChapterWithLessonsResponse(
            UUID id,
            String title,
            String description,
            int orderIndex,
            CourseChapterStatus status,
            List<LessonSummaryInTreeResponse> lessons
    ) {
    }

    public record LessonSummaryInTreeResponse(
            UUID id,
            UUID chapterId,
            String title,
            String summary,
            int orderIndex,
            Integer estimatedMinutes,
            LessonStatus status,
            LessonUnlockRule unlockRule,
            boolean locked,
            String lockReason,
            LessonProgressStatus progressStatus,
            int completionPercent,
            int itemCount
    ) {
    }
}

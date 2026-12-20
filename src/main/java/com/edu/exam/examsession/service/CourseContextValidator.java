package com.edu.exam.examsession.service;

import java.util.UUID;

/**
 * Port đảo chiều phụ thuộc cho {@code examsession} kiểm tra {@code courseId}/{@code lessonId} mà không import {@code course}.
 */
public interface CourseContextValidator {

    void validateCourseBelongsToClassroom(UUID courseId, UUID classroomId);

    void validateLessonBelongsToCourse(UUID lessonId, UUID courseId);
}

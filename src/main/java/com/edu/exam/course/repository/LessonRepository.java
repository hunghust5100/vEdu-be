package com.edu.exam.course.repository;

import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {

    Optional<Lesson> findByIdAndStatusNot(UUID id, LessonStatus excludedStatus);

    Optional<Lesson> findByIdAndCourseIdAndStatusNot(UUID id, UUID courseId, LessonStatus excludedStatus);

    List<Lesson> findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
            UUID courseId,
            LessonStatus excludedStatus
    );

    List<Lesson> findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
            UUID courseId,
            Collection<LessonStatus> statuses
    );

    List<Lesson> findByChapterIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
            UUID chapterId,
            LessonStatus excludedStatus
    );

    List<Lesson> findByChapterIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
            UUID chapterId,
            Collection<LessonStatus> statuses
    );
}

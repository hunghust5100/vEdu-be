package com.edu.exam.course.repository;

import com.edu.exam.course.entity.CourseChapter;
import com.edu.exam.course.entity.CourseChapterStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseChapterRepository extends JpaRepository<CourseChapter, UUID> {

    Optional<CourseChapter> findByIdAndCourseIdAndStatusNot(
            UUID id,
            UUID courseId,
            CourseChapterStatus excludedStatus
    );

    List<CourseChapter> findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
            UUID courseId,
            CourseChapterStatus excludedStatus
    );
}

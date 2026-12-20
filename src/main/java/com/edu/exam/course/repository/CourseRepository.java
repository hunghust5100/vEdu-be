package com.edu.exam.course.repository;

import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, UUID> {

    Optional<Course> findByIdAndStatusNot(UUID id, CourseStatus excludedStatus);

    Optional<Course> findByNumericIdAndStatusNot(Long numericId, CourseStatus excludedStatus);

    List<Course> findByClassroomIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
            UUID classroomId,
            CourseStatus excludedStatus
    );

    List<Course> findByClassroomIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
            UUID classroomId,
            Collection<CourseStatus> statuses
    );

    boolean existsByClassroomIdAndStatusNot(UUID classroomId, CourseStatus excludedStatus);
}

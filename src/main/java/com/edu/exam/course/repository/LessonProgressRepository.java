package com.edu.exam.course.repository;

import com.edu.exam.course.entity.LessonProgress;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, UUID> {

    Optional<LessonProgress> findByLessonIdAndStudentId(UUID lessonId, UUID studentId);

    List<LessonProgress> findByCourseIdAndStudentId(UUID courseId, UUID studentId);

    List<LessonProgress> findByCourseIdAndStudentIdIn(UUID courseId, Collection<UUID> studentIds);
}

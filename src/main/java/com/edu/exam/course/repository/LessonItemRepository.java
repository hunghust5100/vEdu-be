package com.edu.exam.course.repository;

import com.edu.exam.course.entity.LessonItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LessonItemRepository extends JpaRepository<LessonItem, UUID> {

    Optional<LessonItem> findByIdAndLessonIdAndDeletedAtIsNull(UUID id, UUID lessonId);

    List<LessonItem> findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(UUID lessonId);

    List<LessonItem> findByLessonIdInAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(Collection<UUID> lessonIds);

    @Query("""
            SELECT COUNT(li) > 0
            FROM LessonItem li, Lesson l, Course c
            WHERE li.lessonId = l.id
              AND l.courseId = c.id
              AND li.examId = :examId
              AND li.deletedAt IS NULL
              AND l.status <> com.edu.exam.course.entity.LessonStatus.DELETED
              AND c.status <> com.edu.exam.course.entity.CourseStatus.DELETED
            """)
    boolean existsActiveReferenceToExam(@Param("examId") UUID examId);

    @Query("""
            SELECT COUNT(li) > 0
            FROM LessonItem li, Lesson l, Course c
            WHERE li.lessonId = l.id
              AND l.courseId = c.id
              AND li.examSessionId = :examSessionId
              AND li.deletedAt IS NULL
              AND l.status <> com.edu.exam.course.entity.LessonStatus.DELETED
              AND c.status <> com.edu.exam.course.entity.CourseStatus.DELETED
            """)
    boolean existsActiveReferenceToExamSession(@Param("examSessionId") UUID examSessionId);
}

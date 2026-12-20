package com.edu.exam.course.service.impl;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.course.dto.CourseProgressOverviewResponse;
import com.edu.exam.course.dto.CourseProgressOverviewResponse.StudentCourseProgressResponse;
import com.edu.exam.course.dto.LessonProgressResponse;
import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonItem;
import com.edu.exam.course.entity.LessonProgress;
import com.edu.exam.course.entity.LessonProgressStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.course.repository.LessonProgressRepository;
import com.edu.exam.course.repository.LessonRepository;
import com.edu.exam.course.service.LessonProgressService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai theo dõi tiến độ học tập, đánh giá {@code unlockRule} và báo cáo tiến độ cả lớp (batch query).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LessonProgressServiceImpl implements LessonProgressService {

    private final CourseRepository courseRepository;
    private final LessonRepository lessonRepository;
    private final LessonItemRepository lessonItemRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final ClassroomMembershipProvider classroomMembershipProvider;
    private final UserRepository userRepository;

    @Override
    public LockEvaluation evaluateLock(
            Lesson lesson,
            Map<UUID, LessonProgress> progressByLessonId,
            Instant now
    ) {
        LessonUnlockRule rule = lesson.getUnlockRule();
        if (rule == null) {
            return LockEvaluation.UNLOCKED;
        }
        if (rule.openAt() != null && now.isBefore(rule.openAt())) {
            return new LockEvaluation(true, "Lesson opens at " + rule.openAt());
        }
        if (rule.previousLessonId() != null) {
            LessonProgress prev = progressByLessonId.get(rule.previousLessonId());
            if (prev == null || prev.getStatus() != LessonProgressStatus.COMPLETED) {
                return new LockEvaluation(true, "Complete the prerequisite lesson first");
            }
        }
        return LockEvaluation.UNLOCKED;
    }

    @Override
    @Transactional
    public LessonProgressResponse completeLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor) {
        return updateItemCompletion(lessonId, itemId, true, actor);
    }

    @Override
    @Transactional
    public LessonProgressResponse uncompleteLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor) {
        return updateItemCompletion(lessonId, itemId, false, actor);
    }

    @Override
    public CourseProgressOverviewResponse getCourseProgressOverview(UUID courseId, UserPrincipal actor) {
        Course course = courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (!isAdmin(actor) && !classroomMembershipProvider.isTeacherOrOwner(course.getClassroomId(), actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view course progress");
        }

        List<Lesson> publishedLessons = lessonRepository.findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                courseId, List.of(LessonStatus.PUBLISHED)
        );
        int totalPublished = publishedLessons.size();
        Set<UUID> publishedLessonIds = publishedLessons.stream()
                .map(Lesson::getId)
                .collect(Collectors.toSet());

        List<UUID> studentIds = classroomMembershipProvider.findActiveStudentIds(course.getClassroomId());
        if (studentIds.isEmpty()) {
            return new CourseProgressOverviewResponse(courseId, totalPublished, 0, 0.0, List.of());
        }

        Map<UUID, User> usersById = userRepository.findAllById(studentIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Map<UUID, List<LessonProgress>> progressByStudent = lessonProgressRepository
                .findByCourseIdAndStudentIdIn(courseId, studentIds)
                .stream()
                .filter(p -> publishedLessonIds.contains(p.getLessonId()))
                .collect(Collectors.groupingBy(LessonProgress::getStudentId));

        List<StudentCourseProgressResponse> students = new ArrayList<>(studentIds.size());
        double totalPercentSum = 0.0;

        for (UUID studentId : studentIds) {
            User user = usersById.get(studentId);
            List<LessonProgress> records = progressByStudent.getOrDefault(studentId, List.of());
            int completedCount = (int) records.stream()
                    .filter(p -> p.getStatus() == LessonProgressStatus.COMPLETED)
                    .count();
            int percentSum = records.stream().mapToInt(LessonProgress::getCompletionPercent).sum();
            int avgPercent = totalPublished > 0 ? Math.round((float) percentSum / totalPublished) : 0;
            Instant lastAccessed = records.stream()
                    .map(LessonProgress::getLastAccessedAt)
                    .filter(Objects::nonNull)
                    .max(Comparator.naturalOrder())
                    .orElse(null);

            totalPercentSum += avgPercent;
            students.add(new StudentCourseProgressResponse(
                    studentId,
                    user != null ? user.getUsername() : null,
                    user != null ? user.getFullName() : null,
                    user != null ? user.getEmail() : null,
                    completedCount,
                    totalPublished,
                    avgPercent,
                    lastAccessed
            ));
        }

        students.sort(Comparator.comparing(
                s -> s.fullName() != null ? s.fullName() : "",
                String.CASE_INSENSITIVE_ORDER
        ));
        double courseAvg = Math.round((totalPercentSum / studentIds.size()) * 100.0) / 100.0;

        return new CourseProgressOverviewResponse(
                courseId,
                totalPublished,
                studentIds.size(),
                courseAvg,
                students
        );
    }

    private LessonProgressResponse updateItemCompletion(
            UUID lessonId,
            UUID itemId,
            boolean completed,
            UserPrincipal actor
    ) {
        Lesson lesson = lessonRepository.findByIdAndStatusNot(lessonId, LessonStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        Course course = courseRepository.findByIdAndStatusNot(lesson.getCourseId(), CourseStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        boolean adminOrTeacher = isAdmin(actor)
                || classroomMembershipProvider.isTeacherOrOwner(course.getClassroomId(), actor.getId());
        if (!adminOrTeacher) {
            if (!classroomMembershipProvider.isActiveMember(course.getClassroomId(), actor.getId())) {
                throw new AppException(ErrorCode.FORBIDDEN, "You are not an active member of this classroom");
            }
            if (course.getStatus() != CourseStatus.PUBLISHED || lesson.getStatus() != LessonStatus.PUBLISHED) {
                throw new AppException(ErrorCode.LESSON_NOT_FOUND);
            }
            Map<UUID, LessonProgress> myCourseProgress = lessonProgressRepository
                    .findByCourseIdAndStudentId(course.getId(), actor.getId())
                    .stream()
                    .collect(Collectors.toMap(LessonProgress::getLessonId, Function.identity()));
            LockEvaluation lock = evaluateLock(lesson, myCourseProgress, Instant.now());
            if (lock.locked()) {
                throw new AppException(ErrorCode.LESSON_LOCKED, lock.reason());
            }
        }

        lessonItemRepository.findByIdAndLessonIdAndDeletedAtIsNull(itemId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_ITEM_NOT_FOUND));

        List<LessonItem> allActiveItems = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);

        Instant now = Instant.now();
        LessonProgress progress = lessonProgressRepository
                .findByLessonIdAndStudentId(lessonId, actor.getId())
                .orElseGet(() -> LessonProgress.builder()
                        .lessonId(lessonId)
                        .courseId(course.getId())
                        .classroomId(course.getClassroomId())
                        .studentId(actor.getId())
                        .status(LessonProgressStatus.NOT_STARTED)
                        .completedItemIds(new ArrayList<>())
                        .completionPercent(0)
                        .build());

        Set<UUID> completedSet = new LinkedHashSet<>(
                progress.getCompletedItemIds() != null ? progress.getCompletedItemIds() : List.of()
        );
        if (completed) {
            completedSet.add(itemId);
        } else {
            completedSet.remove(itemId);
        }

        Set<UUID> activeItemIds = allActiveItems.stream().map(LessonItem::getId).collect(Collectors.toSet());
        completedSet.retainAll(activeItemIds);

        List<LessonItem> requiredItems = allActiveItems.stream().filter(LessonItem::isRequired).toList();
        List<LessonItem> denominatorItems = requiredItems.isEmpty() ? allActiveItems : requiredItems;

        int percent;
        if (denominatorItems.isEmpty()) {
            percent = 100;
        } else {
            long doneRequired = denominatorItems.stream()
                    .filter(item -> completedSet.contains(item.getId()))
                    .count();
            percent = (int) Math.round((doneRequired * 100.0) / denominatorItems.size());
        }

        LessonProgressStatus newStatus;
        Instant completedAt = progress.getCompletedAt();
        if (percent >= 100 && !denominatorItems.isEmpty()) {
            newStatus = LessonProgressStatus.COMPLETED;
            if (completedAt == null) {
                completedAt = now;
            }
        } else if (!completedSet.isEmpty()) {
            newStatus = LessonProgressStatus.IN_PROGRESS;
            completedAt = null;
        } else {
            newStatus = LessonProgressStatus.NOT_STARTED;
            completedAt = null;
        }

        progress.setCompletedItemIds(new ArrayList<>(completedSet));
        progress.setCompletionPercent(percent);
        progress.setStatus(newStatus);
        progress.setLastAccessedAt(now);
        progress.setCompletedAt(completedAt);

        LessonProgress saved = lessonProgressRepository.save(progress);
        return new LessonProgressResponse(
                saved.getLessonId(),
                saved.getCourseId(),
                saved.getStudentId(),
                saved.getStatus(),
                saved.getCompletionPercent(),
                saved.getCompletedItemIds(),
                saved.getLastAccessedAt(),
                saved.getCompletedAt()
        );
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }
}

package com.edu.exam.course.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonItem;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.entity.LessonProgress;
import com.edu.exam.course.entity.LessonProgressStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.course.repository.LessonProgressRepository;
import com.edu.exam.course.repository.LessonRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LessonProgressServiceImplTest {

    @Mock private CourseRepository courseRepository;
    @Mock private LessonRepository lessonRepository;
    @Mock private LessonItemRepository lessonItemRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private ClassroomMembershipProvider classroomMembershipProvider;
    @Mock private UserRepository userRepository;

    @InjectMocks private LessonProgressServiceImpl service;

    @Test
    void evaluateLock_checksOpenAtAndPreviousLessonCompletion() {
        UUID prevId = UUID.randomUUID();
        Lesson futureLesson = Lesson.builder()
                .unlockRule(new LessonUnlockRule(null, Instant.now().plus(1, ChronoUnit.DAYS)))
                .build();
        assertThat(service.evaluateLock(futureLesson, Map.of(), Instant.now()).locked()).isTrue();

        Lesson chainedLesson = Lesson.builder()
                .unlockRule(new LessonUnlockRule(prevId, null))
                .build();
        assertThat(service.evaluateLock(chainedLesson, Map.of(), Instant.now()).locked()).isTrue();

        LessonProgress donePrev = LessonProgress.builder()
                .lessonId(prevId)
                .status(LessonProgressStatus.COMPLETED)
                .build();
        assertThat(service.evaluateLock(chainedLesson, Map.of(prevId, donePrev), Instant.now()).locked()).isFalse();
    }

    @Test
    void completeLessonItem_blocksLockedLessonAndComputesRequiredPercent() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID req1Id = UUID.randomUUID();
        UUID req2Id = UUID.randomUUID();
        UUID optId = UUID.randomUUID();
        UserPrincipal student = principal(UserRole.STUDENT, "hs1");

        Course course = Course.builder().numericId(1L).classroomId(classroomId).status(CourseStatus.PUBLISHED).build();
        course.setId(courseId);
        Lesson lockedLesson = Lesson.builder()
                .courseId(courseId)
                .status(LessonStatus.PUBLISHED)
                .unlockRule(new LessonUnlockRule(UUID.randomUUID(), null))
                .build();
        lockedLesson.setId(lessonId);

        when(lessonRepository.findByIdAndStatusNot(lessonId, LessonStatus.DELETED)).thenReturn(Optional.of(lockedLesson));
        when(courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)).thenReturn(Optional.of(course));
        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, student.getId())).thenReturn(false);
        when(classroomMembershipProvider.isActiveMember(classroomId, student.getId())).thenReturn(true);
        when(lessonProgressRepository.findByCourseIdAndStudentId(courseId, student.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> service.completeLessonItem(lessonId, req1Id, student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.LESSON_LOCKED);

        // Mở khóa và hoàn thành 1/2 mục bắt buộc => 50% IN_PROGRESS
        lockedLesson.setUnlockRule(null);
        LessonItem req1 = LessonItem.builder().lessonId(lessonId).itemType(LessonItemType.RICH_CONTENT).required(true).build();
        req1.setId(req1Id);
        LessonItem req2 = LessonItem.builder().lessonId(lessonId).itemType(LessonItemType.DOCUMENT).required(true).build();
        req2.setId(req2Id);
        LessonItem opt = LessonItem.builder().lessonId(lessonId).itemType(LessonItemType.VIDEO).required(false).build();
        opt.setId(optId);

        when(lessonItemRepository.findByIdAndLessonIdAndDeletedAtIsNull(req1Id, lessonId)).thenReturn(Optional.of(req1));
        when(lessonItemRepository.findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId))
                .thenReturn(List.of(req1, req2, opt));
        when(lessonProgressRepository.findByLessonIdAndStudentId(lessonId, student.getId())).thenReturn(Optional.empty());
        when(lessonProgressRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var p1 = service.completeLessonItem(lessonId, req1Id, student);
        assertThat(p1.completionPercent()).isEqualTo(50);
        assertThat(p1.status()).isEqualTo(LessonProgressStatus.IN_PROGRESS);
    }

    @Test
    void getCourseProgressOverview_aggregatesBatchForTeacher() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID lesson1Id = UUID.randomUUID();
        UUID lesson2Id = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        Course course = Course.builder().numericId(1L).classroomId(classroomId).status(CourseStatus.PUBLISHED).build();
        course.setId(courseId);
        Lesson l1 = Lesson.builder().courseId(courseId).status(LessonStatus.PUBLISHED).build();
        l1.setId(lesson1Id);
        Lesson l2 = Lesson.builder().courseId(courseId).status(LessonStatus.PUBLISHED).build();
        l2.setId(lesson2Id);
        User stu = User.builder().username("hs1").fullName("Nguyen Van A").email("a@vedu.vn").role(UserRole.STUDENT).build();
        stu.setId(studentId);
        LessonProgress prog1 = LessonProgress.builder()
                .lessonId(lesson1Id).courseId(courseId).studentId(studentId)
                .status(LessonProgressStatus.COMPLETED).completionPercent(100).lastAccessedAt(Instant.now()).build();

        when(courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)).thenReturn(Optional.of(course));
        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, teacher.getId())).thenReturn(true);
        when(lessonRepository.findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(courseId, List.of(LessonStatus.PUBLISHED)))
                .thenReturn(List.of(l1, l2));
        when(classroomMembershipProvider.findActiveStudentIds(classroomId)).thenReturn(List.of(studentId));
        when(userRepository.findAllById(List.of(studentId))).thenReturn(List.of(stu));
        when(lessonProgressRepository.findByCourseIdAndStudentIdIn(courseId, List.of(studentId))).thenReturn(List.of(prog1));

        var overview = service.getCourseProgressOverview(courseId, teacher);
        assertThat(overview.totalPublishedLessons()).isEqualTo(2);
        assertThat(overview.totalActiveStudents()).isEqualTo(1);
        assertThat(overview.averageProgressPercent()).isEqualTo(50.0);
        assertThat(overview.students().getFirst().completedLessons()).isEqualTo(1);
    }

    private UserPrincipal principal(UserRole role, String username) {
        User user = User.builder()
                .username(username)
                .email(username + "@vedu.vn")
                .passwordHash("hash")
                .fullName("Test " + username)
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}

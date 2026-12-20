package com.edu.exam.course.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.course.dto.CloneCourseRequest;
import com.edu.exam.course.dto.ReorderIdsRequest;
import com.edu.exam.course.dto.SaveLessonItemRequest;
import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseChapter;
import com.edu.exam.course.entity.CourseChapterStatus;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonItem;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import com.edu.exam.course.model.PracticeItemConfig;
import com.edu.exam.course.repository.CourseChapterRepository;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.course.repository.LessonProgressRepository;
import com.edu.exam.course.repository.LessonRepository;
import com.edu.exam.course.service.CourseClassroomDeletionHook;
import com.edu.exam.course.service.CourseExamDeletionHook;
import com.edu.exam.course.service.LessonProgressService;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CourseServiceImplTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseChapterRepository chapterRepository;
    @Mock private LessonRepository lessonRepository;
    @Mock private LessonItemRepository lessonItemRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private ClassroomMembershipProvider classroomMembershipProvider;
    @Mock private LessonProgressService lessonProgressService;
    @Mock private ContentBlockService contentBlockService;
    @Mock private FileStorageService fileStorageService;
    @Mock private ExamRepository examRepository;
    @Mock private NumericIdGenerator numericIdGenerator;
    @Mock private ExamSessionAccessProvider examSessionAccessProvider;

    private CourseServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CourseServiceImpl(
                courseRepository,
                chapterRepository,
                lessonRepository,
                lessonItemRepository,
                lessonProgressRepository,
                classroomMembershipProvider,
                lessonProgressService,
                contentBlockService,
                fileStorageService,
                examRepository,
                numericIdGenerator,
                examSessionAccessProvider
        );
    }

    @Test
    void addLessonItem_allowsExamSessionWhenManagerAndResolvesBrief() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        mockCourseAndLessonForManage(classroomId, courseId, lessonId, teacher);

        ExamSession session = ExamSession.builder()
                .numericId(5L).examId(examId).title("Kiểm tra 15p")
                .durationMinutes(15).maxAttempts(1).status(ExamSessionStatus.PUBLISHED)
                .ownerId(teacher.getId()).build();
        session.setId(sessionId);

        when(examSessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(examSessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(examSessionAccessProvider.findBriefsByIds(any())).thenReturn(Map.of(
                sessionId, new ExamSessionAccessProvider.ExamSessionBrief(
                        sessionId, 5L, examId, "Kiểm tra 15p", classroomId, null, null, 15, 1, ExamSessionStatus.PUBLISHED
                )
        ));
        when(lessonItemRepository.findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId))
                .thenReturn(List.of());
        when(lessonItemRepository.save(any())).thenAnswer(inv -> {
            LessonItem li = inv.getArgument(0);
            li.setId(UUID.randomUUID());
            return li;
        });

        var resp = service.addLessonItem(
                lessonId,
                new SaveLessonItemRequest(LessonItemType.EXAM_SESSION, "Kiểm tra 15p", null, null, null, sessionId, null, true),
                teacher
        );

        assertThat(resp.examSessionId()).isEqualTo(sessionId);
        assertThat(resp.examSessionBrief()).isNotNull();
        assertThat(resp.examSessionBrief().title()).isEqualTo("Kiểm tra 15p");
    }

    @Test
    void addLessonItem_practiceExamReturnsBriefWithoutAnswers() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        mockCourseAndLessonForManage(classroomId, courseId, lessonId, teacher);

        Exam exam = Exam.builder()
                .numericId(10L)
                .title("Đề luyện Hàm số")
                .subject("Toán")
                .grade("12")
                .durationMinutes(45)
                .totalQuestions(20)
                .totalPoints(BigDecimal.TEN)
                .status(ExamStatus.PUBLISHED)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        exam.setId(examId);

        when(examRepository.findByIdAndStatusNot(examId, ExamStatus.DELETED)).thenReturn(Optional.of(exam));
        when(examRepository.findAllByIdIn(any())).thenReturn(List.of(exam));
        when(lessonItemRepository.findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId))
                .thenReturn(List.of());
        when(lessonItemRepository.save(any())).thenAnswer(inv -> {
            LessonItem li = inv.getArgument(0);
            li.setId(UUID.randomUUID());
            return li;
        });

        var resp = service.addLessonItem(
                lessonId,
                new SaveLessonItemRequest(
                        LessonItemType.PRACTICE_EXAM,
                        "Luyện tập đề 1",
                        null,
                        null,
                        examId,
                        null,
                        new PracticeItemConfig(45, true, true, false),
                        true
                ),
                teacher
        );

        assertThat(resp.examBrief()).isNotNull();
        assertThat(resp.examBrief().title()).isEqualTo("Đề luyện Hàm số");
        assertThat(resp.examBrief().numericId()).isEqualTo(10L);
    }

    @Test
    void updateLessonItem_coTeacherKeepingExistingImage_skipsNewMediaValidation() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        UUID existingImgId = UUID.randomUUID();
        UserPrincipal coTeacher = principal(UserRole.TEACHER, "gv2");
        mockCourseAndLessonForManage(classroomId, courseId, lessonId, coTeacher);

        List<ContentBlock> blocks = List.of(
                new ContentBlock.ImageBlock(existingImgId, null, null, "alt", "cap", "figure", null)
        );
        LessonItem existing = LessonItem.builder()
                .lessonId(lessonId)
                .itemType(LessonItemType.RICH_CONTENT)
                .title("Bài giảng cũ")
                .contentBlocks(blocks)
                .build();
        existing.setId(itemId);

        when(lessonItemRepository.findByIdAndLessonIdAndDeletedAtIsNull(itemId, lessonId))
                .thenReturn(Optional.of(existing));
        doAnswer(inv -> {
            java.util.Set<UUID> sink = inv.getArgument(1);
            sink.add(existingImgId);
            return null;
        }).when(contentBlockService).collectFileIds(eq(blocks), any());
        when(contentBlockService.normalizeAndCollectMedia(eq(blocks), eq(true), eq("contentBlocks"), any()))
                .thenAnswer(inv -> {
                    Map<UUID, String> collector = inv.getArgument(3);
                    collector.put(existingImgId, "image/");
                    return blocks;
                });
        when(contentBlockService.enrichMediaUrls(any(), any())).thenReturn(blocks);
        when(fileStorageService.resolvePresignedUrls(any(), any()))
                .thenReturn(Map.of(existingImgId, "https://signed/img.png"));
        when(lessonItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateLessonItem(
                lessonId,
                itemId,
                new SaveLessonItemRequest(LessonItemType.RICH_CONTENT, "Bài giảng mới", blocks, null, null, null, null, true),
                coTeacher
        );

        // Collector truyền vào validateCollectedMedia phải rỗng (vì fileId không đổi)
        verify(contentBlockService).validateCollectedMedia(eq(Map.of()), eq(coTeacher));
    }

    @Test
    void cloneCourse_remapsUnlockRulePreviousLessonIdAndSkipsExamSession() {
        UUID srcClassId = UUID.randomUUID();
        UUID dstClassId = UUID.randomUUID();
        UUID srcCourseId = UUID.randomUUID();
        UUID srcChapterId = UUID.randomUUID();
        UUID srcLesson1Id = UUID.randomUUID();
        UUID srcLesson2Id = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");

        Course srcCourse = Course.builder()
                .numericId(1L)
                .classroomId(srcClassId)
                .title("Khóa Toán 12")
                .status(CourseStatus.PUBLISHED)
                .ownerId(teacher.getId())
                .build();
        srcCourse.setId(srcCourseId);

        CourseChapter srcChapter = CourseChapter.builder()
                .courseId(srcCourseId)
                .title("Chương 1")
                .orderIndex(0)
                .status(CourseChapterStatus.ACTIVE)
                .build();
        srcChapter.setId(srcChapterId);

        Lesson l1 = Lesson.builder()
                .courseId(srcCourseId)
                .chapterId(srcChapterId)
                .title("Bài 1")
                .orderIndex(0)
                .status(LessonStatus.PUBLISHED)
                .build();
        l1.setId(srcLesson1Id);

        Lesson l2 = Lesson.builder()
                .courseId(srcCourseId)
                .chapterId(srcChapterId)
                .title("Bài 2")
                .orderIndex(1)
                .status(LessonStatus.PUBLISHED)
                .unlockRule(new LessonUnlockRule(srcLesson1Id, null))
                .build();
        l2.setId(srcLesson2Id);

        LessonItem examSessionItem = LessonItem.builder()
                .lessonId(srcLesson1Id)
                .itemType(LessonItemType.EXAM_SESSION)
                .title("Bỏ qua khi clone")
                .build();
        LessonItem textItem = LessonItem.builder()
                .lessonId(srcLesson1Id)
                .itemType(LessonItemType.RICH_CONTENT)
                .title("Giữ lại")
                .contentBlocks(List.of(new ContentBlock.TextBlock("Nội dung")))
                .build();

        when(courseRepository.findByIdAndStatusNot(srcCourseId, CourseStatus.DELETED))
                .thenReturn(Optional.of(srcCourse));
        when(classroomMembershipProvider.isTeacherOrOwner(srcClassId, teacher.getId())).thenReturn(true);
        when(classroomMembershipProvider.isTeacherOrOwner(dstClassId, teacher.getId())).thenReturn(true);
        when(classroomMembershipProvider.isClassroomActive(dstClassId)).thenReturn(true);
        when(numericIdGenerator.nextId(NumericIdSequence.COURSE)).thenReturn(2L);
        when(courseRepository.save(any())).thenAnswer(inv -> {
            Course c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(UUID.randomUUID());
            }
            return c;
        });
        when(chapterRepository.findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                eq(srcCourseId), eq(CourseChapterStatus.DELETED)
        )).thenReturn(List.of(srcChapter));
        when(chapterRepository.save(any())).thenAnswer(inv -> {
            CourseChapter ch = inv.getArgument(0);
            if (ch.getId() == null) {
                ch.setId(UUID.randomUUID());
            }
            return ch;
        });
        when(lessonRepository.findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                eq(srcCourseId), eq(LessonStatus.DELETED)
        )).thenReturn(List.of(l1, l2));
        when(lessonRepository.save(any())).thenAnswer(inv -> {
            Lesson l = inv.getArgument(0);
            if (l.getId() == null) {
                l.setId(UUID.randomUUID());
            }
            return l;
        });
        when(lessonItemRepository.findByLessonIdInAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(any()))
                .thenReturn(List.of(examSessionItem, textItem));
        when(lessonItemRepository.saveAll(any())).thenAnswer(inv -> {
            List<LessonItem> list = inv.getArgument(0);
            assertThat(list).hasSize(1);
            assertThat(list.getFirst().getItemType()).isEqualTo(LessonItemType.RICH_CONTENT);
            return list;
        });
        when(lessonRepository.saveAll(any())).thenAnswer(inv -> {
            List<Lesson> saved = inv.getArgument(0);
            Lesson clonedL2 = saved.stream().filter(l -> "Bài 2".equals(l.getTitle())).findFirst().orElseThrow();
            Lesson clonedL1 = saved.stream().filter(l -> "Bài 1".equals(l.getTitle())).findFirst().orElseThrow();
            assertThat(clonedL2.getUnlockRule()).isNotNull();
            assertThat(clonedL2.getUnlockRule().previousLessonId()).isEqualTo(clonedL1.getId());
            return saved;
        });

        var result = service.cloneCourse(
                srcCourseId,
                new CloneCourseRequest(dstClassId, "Khóa Toán 12 - Lớp B", false),
                teacher
        );

        assertThat(result.title()).isEqualTo("Khóa Toán 12 - Lớp B");
        assertThat(result.status()).isEqualTo(CourseStatus.DRAFT);
        assertThat(result.classroomId()).isEqualTo(dstClassId);
    }

    @Test
    void reorderChapters_rejectsMismatchedOrDuplicateIds() {
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        UUID c1Id = UUID.randomUUID();
        UUID c2Id = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        Course course = Course.builder().numericId(1L).classroomId(classroomId).title("C").ownerId(teacher.getId()).build();
        course.setId(courseId);
        CourseChapter c1 = CourseChapter.builder().courseId(courseId).title("C1").orderIndex(0).build();
        c1.setId(c1Id);
        CourseChapter c2 = CourseChapter.builder().courseId(courseId).title("C2").orderIndex(1).build();
        c2.setId(c2Id);

        when(courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)).thenReturn(Optional.of(course));
        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, teacher.getId())).thenReturn(true);
        when(chapterRepository.findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                courseId, CourseChapterStatus.DELETED
        )).thenReturn(List.of(c1, c2));

        assertThatThrownBy(() -> service.reorderChapters(courseId, new ReorderIdsRequest(List.of(c1Id)), teacher))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(chapterRepository, never()).saveAll(any());
    }

    @Test
    void deletionHooks_blockDeletingClassroomWithCoursesAndExamInUse() {
        UUID classroomId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();

        when(courseRepository.existsByClassroomIdAndStatusNot(classroomId, CourseStatus.DELETED)).thenReturn(true);
        CourseClassroomDeletionHook classHook = new CourseClassroomDeletionHook(courseRepository);
        assertThatThrownBy(() -> classHook.assertCanDeleteClassroom(classroomId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CLASSROOM_IN_USE);

        when(lessonItemRepository.existsActiveReferenceToExam(examId)).thenReturn(true);
        CourseExamDeletionHook examHook = new CourseExamDeletionHook(lessonItemRepository);
        assertThatThrownBy(() -> examHook.assertCanDeleteExam(examId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.EXAM_IN_USE);
    }

    private void mockCourseAndLessonForManage(UUID classroomId, UUID courseId, UUID lessonId, UserPrincipal teacher) {
        Course course = Course.builder()
                .numericId(1L)
                .classroomId(classroomId)
                .title("Khóa Toán")
                .status(CourseStatus.PUBLISHED)
                .ownerId(teacher.getId())
                .build();
        course.setId(courseId);
        Lesson lesson = Lesson.builder()
                .courseId(courseId)
                .chapterId(UUID.randomUUID())
                .title("Bài 1")
                .status(LessonStatus.DRAFT)
                .build();
        lesson.setId(lessonId);

        when(lessonRepository.findByIdAndStatusNot(lessonId, LessonStatus.DELETED)).thenReturn(Optional.of(lesson));
        when(courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)).thenReturn(Optional.of(course));
        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, teacher.getId())).thenReturn(true);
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

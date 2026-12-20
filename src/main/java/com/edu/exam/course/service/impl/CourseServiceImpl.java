package com.edu.exam.course.service.impl;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.course.dto.CloneCourseRequest;
import com.edu.exam.course.dto.CourseChapterResponse;
import com.edu.exam.course.dto.CourseDetailResponse;
import com.edu.exam.course.dto.CourseDetailResponse.ChapterWithLessonsResponse;
import com.edu.exam.course.dto.CourseDetailResponse.LessonSummaryInTreeResponse;
import com.edu.exam.course.dto.CourseSummaryResponse;
import com.edu.exam.course.dto.CreateCourseRequest;
import com.edu.exam.course.dto.LessonDetailResponse;
import com.edu.exam.course.dto.LessonExamBriefResponse;
import com.edu.exam.course.dto.LessonExamSessionBriefResponse;
import com.edu.exam.course.dto.LessonItemResponse;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.examsession.service.ExamSessionAccessProvider.ExamSessionBrief;
import com.edu.exam.course.dto.ReorderIdsRequest;
import com.edu.exam.course.dto.SaveChapterRequest;
import com.edu.exam.course.dto.SaveLessonItemRequest;
import com.edu.exam.course.dto.SaveLessonRequest;
import com.edu.exam.course.dto.UpdateCourseRequest;
import com.edu.exam.course.dto.UpdateCourseStatusRequest;
import com.edu.exam.course.dto.UpdateLessonStatusRequest;
import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseChapter;
import com.edu.exam.course.entity.CourseChapterStatus;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonItem;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.entity.LessonProgress;
import com.edu.exam.course.entity.LessonProgressStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.model.LessonUnlockRule;
import com.edu.exam.course.model.PracticeItemConfig;
import com.edu.exam.course.repository.CourseChapterRepository;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.course.repository.LessonProgressRepository;
import com.edu.exam.course.repository.LessonRepository;
import com.edu.exam.course.service.CourseService;
import com.edu.exam.course.service.LessonProgressService;
import com.edu.exam.course.service.LessonProgressService.LockEvaluation;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.UserRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 * Triển khai nghiệp vụ quản trị phân cấp Khóa học → Chương → Bài học → Mục nội dung / Đề thi.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseServiceImpl implements CourseService {

    private static final Set<String> ALLOWED_DOCUMENT_EXACT_MIMES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );
    private static final Set<String> ALLOWED_DOCUMENT_MIME_PREFIXES = Set.of("image/");
    private static final Set<String> ALLOWED_VIDEO_MIME_PREFIXES = Set.of("video/");

    private final CourseRepository courseRepository;
    private final CourseChapterRepository chapterRepository;
    private final LessonRepository lessonRepository;
    private final LessonItemRepository lessonItemRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final ClassroomMembershipProvider classroomMembershipProvider;
    private final LessonProgressService lessonProgressService;
    private final ContentBlockService contentBlockService;
    private final FileStorageService fileStorageService;
    private final ExamRepository examRepository;
    private final NumericIdGenerator numericIdGenerator;
    private final ExamSessionAccessProvider examSessionAccessProvider;

    @Override
    @Transactional
    public CourseSummaryResponse createCourse(UUID classroomId, CreateCourseRequest request, UserPrincipal actor) {
        assertCanManageClassroom(classroomId, actor);
        if (!classroomMembershipProvider.isClassroomActive(classroomId)) {
            throw new AppException(ErrorCode.CLASSROOM_INVALID_STATE, "Classroom is not ACTIVE");
        }
        if (request.coverFileId() != null) {
            fileStorageService.validateAccessibleMediaFiles(Map.of(request.coverFileId(), "image/"), actor);
        }

        int nextOrder = courseRepository
                .findByClassroomIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(classroomId, CourseStatus.DELETED)
                .size();

        Course course = Course.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.COURSE))
                .classroomId(classroomId)
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .coverFileId(request.coverFileId())
                .orderIndex(nextOrder)
                .status(CourseStatus.DRAFT)
                .ownerId(actor.getId())
                .build();

        Course saved = courseRepository.save(course);
        String coverUrl = saved.getCoverFileId() != null
                ? fileStorageService.resolvePresignedUrls(List.of(saved.getCoverFileId()), null)
                        .get(saved.getCoverFileId())
                : null;
        return toCourseSummary(saved, coverUrl, 0, 0, 0);
    }

    @Override
    public List<CourseSummaryResponse> listCoursesByClassroom(UUID classroomId, UserPrincipal actor) {
        boolean canManage = canManageClassroom(classroomId, actor);
        if (!canManage && !classroomMembershipProvider.isActiveMember(classroomId, actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have access to this classroom");
        }

        List<Course> courses = canManage
                ? courseRepository.findByClassroomIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                        classroomId, CourseStatus.DELETED
                )
                : courseRepository.findByClassroomIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                        classroomId, List.of(CourseStatus.PUBLISHED)
                );

        if (courses.isEmpty()) {
            return List.of();
        }

        Set<UUID> coverIds = courses.stream()
                .map(Course::getCoverFileId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, String> coverUrls = coverIds.isEmpty()
                ? Map.of()
                : fileStorageService.resolvePresignedUrls(coverIds, null);

        List<CourseSummaryResponse> result = new ArrayList<>(courses.size());
        for (Course course : courses) {
            int chapterCount = chapterRepository
                    .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(course.getId(), CourseChapterStatus.DELETED)
                    .size();
            List<Lesson> visibleLessons = canManage
                    ? lessonRepository.findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                            course.getId(), LessonStatus.DELETED
                    )
                    : lessonRepository.findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                            course.getId(), List.of(LessonStatus.PUBLISHED)
                    );
            Set<UUID> visibleLessonIds = visibleLessons.stream().map(Lesson::getId).collect(Collectors.toSet());
            int completedLessons = (int) lessonProgressRepository
                    .findByCourseIdAndStudentId(course.getId(), actor.getId())
                    .stream()
                    .filter(p -> visibleLessonIds.contains(p.getLessonId())
                            && p.getStatus() == LessonProgressStatus.COMPLETED)
                    .count();
            result.add(toCourseSummary(
                    course,
                    course.getCoverFileId() != null ? coverUrls.get(course.getCoverFileId()) : null,
                    chapterCount,
                    visibleLessons.size(),
                    completedLessons
            ));
        }
        return result;
    }

    @Override
    @Transactional
    public List<CourseSummaryResponse> reorderCourses(
            UUID classroomId,
            ReorderIdsRequest request,
            UserPrincipal actor
    ) {
        assertCanManageClassroom(classroomId, actor);
        List<Course> courses = courseRepository
                .findByClassroomIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(classroomId, CourseStatus.DELETED);
        Map<UUID, Course> byId = validateExactReorderIds(
                courses, Course::getId, request.orderedIds(), "course"
        );
        for (int i = 0; i < request.orderedIds().size(); i++) {
            byId.get(request.orderedIds().get(i)).setOrderIndex(i);
        }
        courseRepository.saveAll(courses);
        return listCoursesByClassroom(classroomId, actor);
    }

    @Override
    public CourseDetailResponse getCourseById(UUID courseId, UserPrincipal actor) {
        Course course = findCourseOrThrow(courseId);
        boolean canManage = assertCanReadCourse(course, actor);
        return buildCourseDetail(course, canManage, actor);
    }

    @Override
    public CourseDetailResponse getCourseByNumericId(Long numericId, UserPrincipal actor) {
        Course course = courseRepository.findByNumericIdAndStatusNot(numericId, CourseStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        boolean canManage = assertCanReadCourse(course, actor);
        return buildCourseDetail(course, canManage, actor);
    }

    @Override
    @Transactional
    public CourseDetailResponse updateCourse(UUID courseId, UpdateCourseRequest request, UserPrincipal actor) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);

        if (request.coverFileId() != null && !Objects.equals(request.coverFileId(), course.getCoverFileId())) {
            fileStorageService.validateAccessibleMediaFiles(Map.of(request.coverFileId(), "image/"), actor);
        }

        course.setTitle(request.title().trim());
        course.setDescription(trimToNull(request.description()));
        course.setCoverFileId(request.coverFileId());
        Course saved = courseRepository.save(course);
        return buildCourseDetail(saved, true, actor);
    }

    @Override
    @Transactional
    public CourseDetailResponse updateCourseStatus(
            UUID courseId,
            UpdateCourseStatusRequest request,
            UserPrincipal actor
    ) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);

        if (request.status() == CourseStatus.DELETED) {
            throw new AppException(ErrorCode.COURSE_INVALID_STATE, "Use DELETE endpoint to delete a course");
        }
        course.setStatus(request.status());
        Course saved = courseRepository.save(course);
        return buildCourseDetail(saved, true, actor);
    }

    @Override
    @Transactional
    public CourseDetailResponse cloneCourse(UUID courseId, CloneCourseRequest request, UserPrincipal actor) {
        Course source = findCourseOrThrow(courseId);
        assertCanManageClassroom(source.getClassroomId(), actor);
        UUID targetClassroomId = request.targetClassroomId();
        assertCanManageClassroom(targetClassroomId, actor);
        if (!classroomMembershipProvider.isClassroomActive(targetClassroomId)) {
            throw new AppException(ErrorCode.CLASSROOM_INVALID_STATE, "Target classroom is not ACTIVE");
        }

        boolean copyPublished = Boolean.TRUE.equals(request.copyPublishedStatus());
        int nextOrder = courseRepository
                .findByClassroomIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(targetClassroomId, CourseStatus.DELETED)
                .size();
        String newTitle = request.newTitle() != null && !request.newTitle().isBlank()
                ? request.newTitle().trim()
                : source.getTitle() + " (Copy)";

        Course clonedCourse = Course.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.COURSE))
                .classroomId(targetClassroomId)
                .title(newTitle)
                .description(source.getDescription())
                .coverFileId(source.getCoverFileId())
                .orderIndex(nextOrder)
                .status(copyPublished ? source.getStatus() : CourseStatus.DRAFT)
                .ownerId(actor.getId())
                .build();
        Course savedCourse = courseRepository.save(clonedCourse);

        List<CourseChapter> srcChapters = chapterRepository
                .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(source.getId(), CourseChapterStatus.DELETED);
        Map<UUID, UUID> chapterIdMap = new HashMap<>();
        for (CourseChapter srcCh : srcChapters) {
            CourseChapter newCh = CourseChapter.builder()
                    .courseId(savedCourse.getId())
                    .title(srcCh.getTitle())
                    .description(srcCh.getDescription())
                    .orderIndex(srcCh.getOrderIndex())
                    .status(CourseChapterStatus.ACTIVE)
                    .build();
            CourseChapter savedCh = chapterRepository.save(newCh);
            chapterIdMap.put(srcCh.getId(), savedCh.getId());
        }

        List<Lesson> srcLessons = lessonRepository
                .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(source.getId(), LessonStatus.DELETED);
        Map<UUID, UUID> lessonIdMap = new HashMap<>();
        List<Lesson> savedLessons = new ArrayList<>(srcLessons.size());
        Map<UUID, LessonUnlockRule> pendingUnlockRules = new HashMap<>();

        for (Lesson srcLesson : srcLessons) {
            UUID targetChapterId = chapterIdMap.get(srcLesson.getChapterId());
            if (targetChapterId == null) {
                continue;
            }
            Lesson newLesson = Lesson.builder()
                    .courseId(savedCourse.getId())
                    .chapterId(targetChapterId)
                    .title(srcLesson.getTitle())
                    .summary(srcLesson.getSummary())
                    .orderIndex(srcLesson.getOrderIndex())
                    .estimatedMinutes(srcLesson.getEstimatedMinutes())
                    .status(copyPublished ? srcLesson.getStatus() : LessonStatus.DRAFT)
                    .unlockRule(null)
                    .build();
            Lesson savedLesson = lessonRepository.save(newLesson);
            lessonIdMap.put(srcLesson.getId(), savedLesson.getId());
            savedLessons.add(savedLesson);
            if (srcLesson.getUnlockRule() != null) {
                pendingUnlockRules.put(savedLesson.getId(), srcLesson.getUnlockRule());
            }
        }

        // Remap unlockRule.previousLessonId sang UUID bài học mới tương ứng
        if (!pendingUnlockRules.isEmpty()) {
            for (Lesson savedLesson : savedLessons) {
                LessonUnlockRule rule = pendingUnlockRules.get(savedLesson.getId());
                if (rule != null) {
                    UUID mappedPrev = rule.previousLessonId() != null
                            ? lessonIdMap.get(rule.previousLessonId())
                            : null;
                    if (mappedPrev != null || rule.openAt() != null) {
                        savedLesson.setUnlockRule(new LessonUnlockRule(mappedPrev, rule.openAt()));
                    }
                }
            }
            lessonRepository.saveAll(savedLessons);
        }

        // Sao chép lesson_items (bỏ qua EXAM_SESSION)
        if (!lessonIdMap.isEmpty()) {
            List<LessonItem> srcItems = lessonItemRepository
                    .findByLessonIdInAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonIdMap.keySet());
            List<LessonItem> newItems = new ArrayList<>();
            for (LessonItem srcItem : srcItems) {
                if (srcItem.getItemType() == LessonItemType.EXAM_SESSION) {
                    continue;
                }
                UUID newLessonId = lessonIdMap.get(srcItem.getLessonId());
                if (newLessonId == null) {
                    continue;
                }
                newItems.add(LessonItem.builder()
                        .lessonId(newLessonId)
                        .itemType(srcItem.getItemType())
                        .title(srcItem.getTitle())
                        .orderIndex(srcItem.getOrderIndex())
                        .contentBlocks(srcItem.getContentBlocks())
                        .fileId(srcItem.getFileId())
                        .examId(srcItem.getExamId())
                        .examSessionId(null)
                        .practiceConfig(srcItem.getPracticeConfig())
                        .required(srcItem.isRequired())
                        .build());
            }
            if (!newItems.isEmpty()) {
                lessonItemRepository.saveAll(newItems);
            }
        }

        return buildCourseDetail(savedCourse, true, actor);
    }

    @Override
    @Transactional
    public void deleteCourse(UUID courseId, UserPrincipal actor) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);

        course.setStatus(CourseStatus.DELETED);
        course.setDeletedAt(Instant.now());
        courseRepository.save(course);
    }

    // ---- Chapters ----

    @Override
    @Transactional
    public CourseChapterResponse addChapter(UUID courseId, SaveChapterRequest request, UserPrincipal actor) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);

        int nextOrder = chapterRepository
                .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(courseId, CourseChapterStatus.DELETED)
                .size();
        CourseChapter chapter = CourseChapter.builder()
                .courseId(courseId)
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .orderIndex(nextOrder)
                .status(CourseChapterStatus.ACTIVE)
                .build();
        return toChapterResponse(chapterRepository.save(chapter));
    }

    @Override
    @Transactional
    public CourseChapterResponse updateChapter(
            UUID courseId,
            UUID chapterId,
            SaveChapterRequest request,
            UserPrincipal actor
    ) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);
        CourseChapter chapter = findChapterOrThrow(courseId, chapterId);

        chapter.setTitle(request.title().trim());
        chapter.setDescription(trimToNull(request.description()));
        return toChapterResponse(chapterRepository.save(chapter));
    }

    @Override
    @Transactional
    public List<CourseChapterResponse> reorderChapters(
            UUID courseId,
            ReorderIdsRequest request,
            UserPrincipal actor
    ) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);

        List<CourseChapter> chapters = chapterRepository
                .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(courseId, CourseChapterStatus.DELETED);
        Map<UUID, CourseChapter> byId = validateExactReorderIds(
                chapters, CourseChapter::getId, request.orderedIds(), "chapter"
        );
        for (int i = 0; i < request.orderedIds().size(); i++) {
            byId.get(request.orderedIds().get(i)).setOrderIndex(i);
        }
        chapterRepository.saveAll(chapters);
        return request.orderedIds().stream()
                .map(id -> toChapterResponse(byId.get(id)))
                .toList();
    }

    @Override
    @Transactional
    public void deleteChapter(UUID courseId, UUID chapterId, UserPrincipal actor) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);
        CourseChapter chapter = findChapterOrThrow(courseId, chapterId);

        Instant now = Instant.now();
        chapter.setStatus(CourseChapterStatus.DELETED);
        chapter.setDeletedAt(now);
        chapterRepository.save(chapter);

        List<Lesson> lessons = lessonRepository
                .findByChapterIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(chapterId, LessonStatus.DELETED);
        for (Lesson lesson : lessons) {
            lesson.setStatus(LessonStatus.DELETED);
            lesson.setDeletedAt(now);
        }
        if (!lessons.isEmpty()) {
            lessonRepository.saveAll(lessons);
        }
    }

    // ---- Lessons ----

    @Override
    @Transactional
    public LessonDetailResponse createLesson(
            UUID courseId,
            UUID chapterId,
            SaveLessonRequest request,
            UserPrincipal actor
    ) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);
        findChapterOrThrow(courseId, chapterId);

        validateUnlockRule(courseId, null, request.unlockRule());

        int nextOrder = lessonRepository
                .findByChapterIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(chapterId, LessonStatus.DELETED)
                .size();
        Lesson lesson = Lesson.builder()
                .courseId(courseId)
                .chapterId(chapterId)
                .title(request.title().trim())
                .summary(trimToNull(request.summary()))
                .orderIndex(nextOrder)
                .estimatedMinutes(request.estimatedMinutes())
                .status(LessonStatus.DRAFT)
                .unlockRule(normalizeUnlockRule(request.unlockRule()))
                .build();
        Lesson saved = lessonRepository.save(lesson);
        return buildLessonDetail(saved, List.of(), null);
    }

    @Override
    @Transactional
    public List<LessonSummaryInTreeResponse> reorderLessons(
            UUID courseId,
            UUID chapterId,
            ReorderIdsRequest request,
            UserPrincipal actor
    ) {
        Course course = findCourseOrThrow(courseId);
        assertCanManageClassroom(course.getClassroomId(), actor);
        findChapterOrThrow(courseId, chapterId);

        List<Lesson> lessons = lessonRepository
                .findByChapterIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(chapterId, LessonStatus.DELETED);
        Map<UUID, Lesson> byId = validateExactReorderIds(
                lessons, Lesson::getId, request.orderedIds(), "lesson"
        );
        for (int i = 0; i < request.orderedIds().size(); i++) {
            byId.get(request.orderedIds().get(i)).setOrderIndex(i);
        }
        lessonRepository.saveAll(lessons);

        List<UUID> orderedIds = request.orderedIds();
        Map<UUID, Integer> itemCounts = loadItemCountsByLessonIds(orderedIds);
        return orderedIds.stream()
                .map(id -> {
                    Lesson l = byId.get(id);
                    return new LessonSummaryInTreeResponse(
                            l.getId(),
                            l.getChapterId(),
                            l.getTitle(),
                            l.getSummary(),
                            l.getOrderIndex(),
                            l.getEstimatedMinutes(),
                            l.getStatus(),
                            l.getUnlockRule(),
                            false,
                            null,
                            LessonProgressStatus.NOT_STARTED,
                            0,
                            itemCounts.getOrDefault(l.getId(), 0)
                    );
                })
                .toList();
    }

    @Override
    public LessonDetailResponse getLessonById(UUID lessonId, UserPrincipal actor) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        boolean canManage = assertCanReadCourse(course, actor);

        if (!canManage && lesson.getStatus() != LessonStatus.PUBLISHED) {
            throw new AppException(ErrorCode.LESSON_NOT_FOUND);
        }

        LessonProgress myProgress = lessonProgressRepository
                .findByLessonIdAndStudentId(lessonId, actor.getId())
                .orElse(null);

        if (!canManage) {
            Map<UUID, LessonProgress> progressMap = lessonProgressRepository
                    .findByCourseIdAndStudentId(course.getId(), actor.getId())
                    .stream()
                    .collect(Collectors.toMap(LessonProgress::getLessonId, Function.identity()));
            LockEvaluation lock = lessonProgressService.evaluateLock(lesson, progressMap, Instant.now());
            if (lock.locked()) {
                throw new AppException(ErrorCode.LESSON_LOCKED, lock.reason());
            }
        }

        List<LessonItem> items = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);
        return buildLessonDetail(lesson, items, myProgress);
    }

    @Override
    @Transactional
    public LessonDetailResponse updateLesson(UUID lessonId, SaveLessonRequest request, UserPrincipal actor) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        validateUnlockRule(course.getId(), lesson.getId(), request.unlockRule());

        lesson.setTitle(request.title().trim());
        lesson.setSummary(trimToNull(request.summary()));
        lesson.setEstimatedMinutes(request.estimatedMinutes());
        lesson.setUnlockRule(normalizeUnlockRule(request.unlockRule()));
        Lesson saved = lessonRepository.save(lesson);

        List<LessonItem> items = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);
        LessonProgress myProgress = lessonProgressRepository
                .findByLessonIdAndStudentId(lessonId, actor.getId())
                .orElse(null);
        return buildLessonDetail(saved, items, myProgress);
    }

    @Override
    @Transactional
    public LessonDetailResponse updateLessonStatus(
            UUID lessonId,
            UpdateLessonStatusRequest request,
            UserPrincipal actor
    ) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        if (request.status() == LessonStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete a lesson");
        }
        lesson.setStatus(request.status());
        Lesson saved = lessonRepository.save(lesson);

        List<LessonItem> items = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);
        LessonProgress myProgress = lessonProgressRepository
                .findByLessonIdAndStudentId(lessonId, actor.getId())
                .orElse(null);
        return buildLessonDetail(saved, items, myProgress);
    }

    @Override
    @Transactional
    public void deleteLesson(UUID lessonId, UserPrincipal actor) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        lesson.setStatus(LessonStatus.DELETED);
        lesson.setDeletedAt(Instant.now());
        lessonRepository.save(lesson);
    }

    // ---- Lesson Items ----

    @Override
    @Transactional
    public LessonItemResponse addLessonItem(UUID lessonId, SaveLessonItemRequest request, UserPrincipal actor) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        ValidatedLessonItem validated = validateAndNormalizeItem(request, null, actor);
        int nextOrder = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId)
                .size();

        LessonItem item = LessonItem.builder()
                .lessonId(lessonId)
                .itemType(validated.itemType())
                .title(request.title().trim())
                .orderIndex(nextOrder)
                .contentBlocks(validated.contentBlocks())
                .fileId(validated.fileId())
                .examId(validated.examId())
                .examSessionId(validated.examSessionId())
                .practiceConfig(validated.practiceConfig())
                .required(request.required() == null || request.required())
                .build();

        LessonItem saved = lessonItemRepository.save(item);
        return buildSingleItemResponse(saved);
    }

    @Override
    @Transactional
    public LessonItemResponse updateLessonItem(
            UUID lessonId,
            UUID itemId,
            SaveLessonItemRequest request,
            UserPrincipal actor
    ) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        LessonItem item = lessonItemRepository.findByIdAndLessonIdAndDeletedAtIsNull(itemId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_ITEM_NOT_FOUND));

        ValidatedLessonItem validated = validateAndNormalizeItem(request, item, actor);

        item.setItemType(validated.itemType());
        item.setTitle(request.title().trim());
        item.setContentBlocks(validated.contentBlocks());
        item.setFileId(validated.fileId());
        item.setExamId(validated.examId());
        item.setExamSessionId(validated.examSessionId());
        item.setPracticeConfig(validated.practiceConfig());
        if (request.required() != null) {
            item.setRequired(request.required());
        }

        LessonItem saved = lessonItemRepository.save(item);
        return buildSingleItemResponse(saved);
    }

    @Override
    @Transactional
    public List<LessonItemResponse> reorderLessonItems(
            UUID lessonId,
            ReorderIdsRequest request,
            UserPrincipal actor
    ) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        List<LessonItem> items = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);
        Map<UUID, LessonItem> byId = validateExactReorderIds(
                items, LessonItem::getId, request.orderedIds(), "lesson item"
        );
        for (int i = 0; i < request.orderedIds().size(); i++) {
            byId.get(request.orderedIds().get(i)).setOrderIndex(i);
        }
        lessonItemRepository.saveAll(items);

        List<LessonItem> reordered = request.orderedIds().stream().map(byId::get).toList();
        return buildItemResponses(reordered, Set.of());
    }

    @Override
    @Transactional
    public void deleteLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor) {
        Lesson lesson = findLessonOrThrow(lessonId);
        Course course = findCourseOrThrow(lesson.getCourseId());
        assertCanManageClassroom(course.getClassroomId(), actor);

        LessonItem item = lessonItemRepository.findByIdAndLessonIdAndDeletedAtIsNull(itemId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_ITEM_NOT_FOUND));
        item.setDeletedAt(Instant.now());
        lessonItemRepository.save(item);
    }

    // ---- Validation Helpers ----

    private ValidatedLessonItem validateAndNormalizeItem(
            SaveLessonItemRequest request,
            LessonItem existing,
            UserPrincipal actor
    ) {
        LessonItemType type = request.itemType();

        // Thu thập fileId đang có trong item cũ để tránh chặn CO_TEACHER khi giữ nguyên media PRIVATE của OWNER
        Set<UUID> existingBlockFileIds = new LinkedHashSet<>();
        if (existing != null && existing.getContentBlocks() != null) {
            contentBlockService.collectFileIds(existing.getContentBlocks(), existingBlockFileIds);
        }
        UUID existingFileId = existing != null ? existing.getFileId() : null;
        UUID existingExamId = existing != null ? existing.getExamId() : null;
        UUID existingSessionId = existing != null ? existing.getExamSessionId() : null;

        Map<UUID, String> blockMediaCollector = new LinkedHashMap<>();
        List<ContentBlock> normalizedBlocks = null;
        if (type == LessonItemType.RICH_CONTENT) {
            normalizedBlocks = contentBlockService.normalizeAndCollectMedia(
                    request.contentBlocks(), true, "contentBlocks", blockMediaCollector
            );
        } else if (request.contentBlocks() != null && !request.contentBlocks().isEmpty()) {
            normalizedBlocks = contentBlockService.normalizeAndCollectMedia(
                    request.contentBlocks(), false, "contentBlocks", blockMediaCollector
            );
        }

        // Chỉ kiểm tra quyền sở hữu đối với fileId mới thêm hoặc thay đổi
        Map<UUID, String> newBlockMedia = new LinkedHashMap<>();
        blockMediaCollector.forEach((fid, prefix) -> {
            if (!existingBlockFileIds.contains(fid)) {
                newBlockMedia.put(fid, prefix);
            }
        });
        contentBlockService.validateCollectedMedia(newBlockMedia, actor);

        UUID fileId = null;
        UUID examId = null;
        UUID examSessionId = null;
        PracticeItemConfig practiceConfig = null;

        switch (type) {
            case RICH_CONTENT -> {
                if (request.fileId() != null || request.examId() != null || request.examSessionId() != null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "RICH_CONTENT item must not specify fileId, examId, or examSessionId"
                    );
                }
            }
            case VIDEO -> {
                if (request.fileId() == null) {
                    throw new AppException(ErrorCode.LESSON_ITEM_INVALID, "VIDEO item requires fileId");
                }
                if (request.examId() != null || request.examSessionId() != null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "VIDEO item must not specify examId or examSessionId"
                    );
                }
                if (!Objects.equals(request.fileId(), existingFileId)) {
                    fileStorageService.validateAccessibleFileWithMimeWhitelist(
                            request.fileId(), Set.of(), ALLOWED_VIDEO_MIME_PREFIXES, actor
                    );
                }
                fileId = request.fileId();
            }
            case DOCUMENT -> {
                if (request.fileId() == null) {
                    throw new AppException(ErrorCode.LESSON_ITEM_INVALID, "DOCUMENT item requires fileId");
                }
                if (request.examId() != null || request.examSessionId() != null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "DOCUMENT item must not specify examId or examSessionId"
                    );
                }
                if (!Objects.equals(request.fileId(), existingFileId)) {
                    fileStorageService.validateAccessibleFileWithMimeWhitelist(
                            request.fileId(), ALLOWED_DOCUMENT_EXACT_MIMES, ALLOWED_DOCUMENT_MIME_PREFIXES, actor
                    );
                }
                fileId = request.fileId();
            }
            case PRACTICE_EXAM -> {
                if (request.examId() == null) {
                    throw new AppException(ErrorCode.LESSON_ITEM_INVALID, "PRACTICE_EXAM item requires examId");
                }
                if (request.fileId() != null || request.examSessionId() != null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "PRACTICE_EXAM item must not specify fileId or examSessionId"
                    );
                }
                if (!Objects.equals(request.examId(), existingExamId)) {
                    validateAccessiblePublishedExam(request.examId(), actor);
                }
                if (request.practiceConfig() != null
                        && request.practiceConfig().durationMinutes() != null
                        && request.practiceConfig().durationMinutes() <= 0) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "practiceConfig.durationMinutes must be positive"
                    );
                }
                examId = request.examId();
                practiceConfig = request.practiceConfig();
            }
            case EXAM_SESSION -> {
                if (request.examSessionId() == null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "EXAM_SESSION item requires examSessionId"
                    );
                }
                if (request.fileId() != null || request.examId() != null) {
                    throw new AppException(
                            ErrorCode.LESSON_ITEM_INVALID,
                            "EXAM_SESSION item must not specify fileId or examId"
                    );
                }
                if (!Objects.equals(request.examSessionId(), existingSessionId)) {
                    ExamSession session = examSessionAccessProvider.requireNonDeletedSession(request.examSessionId());
                    if (!examSessionAccessProvider.isManager(session, actor)) {
                        throw new AppException(
                                ErrorCode.FORBIDDEN,
                                "You do not have permission to attach this exam session"
                        );
                    }
                }
                examSessionId = request.examSessionId();
            }
        }

        return new ValidatedLessonItem(type, normalizedBlocks, fileId, examId, examSessionId, practiceConfig);
    }

    private void validateAccessiblePublishedExam(UUID examId, UserPrincipal actor) {
        Exam exam = examRepository.findByIdAndStatusNot(examId, ExamStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_NOT_FOUND));
        if (exam.getStatus() != ExamStatus.PUBLISHED) {
            throw new AppException(
                    ErrorCode.LESSON_ITEM_INVALID,
                    "Only PUBLISHED exams can be attached to a lesson"
            );
        }
        if (!isAdmin(actor)
                && !exam.getOwnerId().equals(actor.getId())
                && exam.getVisibility() != ContentVisibility.PUBLIC) {
            throw new AppException(
                    ErrorCode.FORBIDDEN,
                    "You do not have permission to attach this private exam"
            );
        }
    }

    private void validateUnlockRule(UUID courseId, UUID currentLessonId, LessonUnlockRule rule) {
        if (rule == null || rule.previousLessonId() == null) {
            return;
        }
        if (currentLessonId != null && currentLessonId.equals(rule.previousLessonId())) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "A lesson cannot depend on itself as previousLessonId"
            );
        }
        lessonRepository.findByIdAndCourseIdAndStatusNot(rule.previousLessonId(), courseId, LessonStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "previousLessonId must reference a non-deleted lesson in the same course"
                ));
    }

    private LessonUnlockRule normalizeUnlockRule(LessonUnlockRule rule) {
        if (rule == null || (rule.previousLessonId() == null && rule.openAt() == null)) {
            return null;
        }
        return rule;
    }

    // ---- Response Builders (Batch loading) ----

    private CourseDetailResponse buildCourseDetail(Course course, boolean canManage, UserPrincipal actor) {
        List<CourseChapter> chapters = chapterRepository
                .findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(course.getId(), CourseChapterStatus.DELETED);
        List<Lesson> lessons = canManage
                ? lessonRepository.findByCourseIdAndStatusNotOrderByOrderIndexAscCreatedAtAsc(
                        course.getId(), LessonStatus.DELETED
                )
                : lessonRepository.findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                        course.getId(), List.of(LessonStatus.PUBLISHED)
                );

        Map<UUID, List<Lesson>> lessonsByChapter = lessons.stream()
                .collect(Collectors.groupingBy(Lesson::getChapterId));
        List<UUID> lessonIds = lessons.stream().map(Lesson::getId).toList();
        Map<UUID, Integer> itemCounts = loadItemCountsByLessonIds(lessonIds);

        Map<UUID, LessonProgress> progressMap = lessonProgressRepository
                .findByCourseIdAndStudentId(course.getId(), actor.getId())
                .stream()
                .collect(Collectors.toMap(LessonProgress::getLessonId, Function.identity()));

        Instant now = Instant.now();
        int completedLessons = 0;

        List<ChapterWithLessonsResponse> chapterResponses = new ArrayList<>(chapters.size());
        for (CourseChapter ch : chapters) {
            List<Lesson> chLessons = lessonsByChapter.getOrDefault(ch.getId(), List.of());
            List<LessonSummaryInTreeResponse> lessonSummaries = new ArrayList<>(chLessons.size());
            for (Lesson lesson : chLessons) {
                LessonProgress prog = progressMap.get(lesson.getId());
                LessonProgressStatus pStatus = prog != null ? prog.getStatus() : LessonProgressStatus.NOT_STARTED;
                int percent = prog != null ? prog.getCompletionPercent() : 0;
                if (pStatus == LessonProgressStatus.COMPLETED) {
                    completedLessons++;
                }
                LockEvaluation lock = canManage
                        ? LockEvaluation.UNLOCKED
                        : lessonProgressService.evaluateLock(lesson, progressMap, now);
                lessonSummaries.add(new LessonSummaryInTreeResponse(
                        lesson.getId(),
                        lesson.getChapterId(),
                        lesson.getTitle(),
                        lesson.getSummary(),
                        lesson.getOrderIndex(),
                        lesson.getEstimatedMinutes(),
                        lesson.getStatus(),
                        lesson.getUnlockRule(),
                        lock.locked(),
                        lock.reason(),
                        pStatus,
                        percent,
                        itemCounts.getOrDefault(lesson.getId(), 0)
                ));
            }
            chapterResponses.add(new ChapterWithLessonsResponse(
                    ch.getId(),
                    ch.getTitle(),
                    ch.getDescription(),
                    ch.getOrderIndex(),
                    ch.getStatus(),
                    lessonSummaries
            ));
        }

        int totalLessons = lessons.size();
        int coursePercent = totalLessons > 0 ? Math.round((completedLessons * 100.0f) / totalLessons) : 0;
        String coverUrl = course.getCoverFileId() != null
                ? fileStorageService.resolvePresignedUrls(List.of(course.getCoverFileId()), null)
                        .get(course.getCoverFileId())
                : null;

        return new CourseDetailResponse(
                course.getId(),
                course.getNumericId(),
                course.getClassroomId(),
                course.getTitle(),
                course.getDescription(),
                course.getCoverFileId(),
                coverUrl,
                course.getOrderIndex(),
                course.getStatus(),
                course.getOwnerId(),
                course.getVersion(),
                totalLessons,
                completedLessons,
                coursePercent,
                chapterResponses,
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }

    private LessonDetailResponse buildLessonDetail(
            Lesson lesson,
            List<LessonItem> items,
            LessonProgress progress
    ) {
        Set<UUID> completedIds = progress != null && progress.getCompletedItemIds() != null
                ? new LinkedHashSet<>(progress.getCompletedItemIds())
                : Set.of();
        List<LessonItemResponse> itemResponses = buildItemResponses(items, completedIds);

        return new LessonDetailResponse(
                lesson.getId(),
                lesson.getCourseId(),
                lesson.getChapterId(),
                lesson.getTitle(),
                lesson.getSummary(),
                lesson.getOrderIndex(),
                lesson.getEstimatedMinutes(),
                lesson.getStatus(),
                lesson.getUnlockRule(),
                progress != null ? progress.getStatus() : LessonProgressStatus.NOT_STARTED,
                progress != null ? progress.getCompletionPercent() : 0,
                new ArrayList<>(completedIds),
                itemResponses,
                lesson.getVersion(),
                lesson.getCreatedAt(),
                lesson.getUpdatedAt()
        );
    }

    private LessonItemResponse buildSingleItemResponse(LessonItem item) {
        return buildItemResponses(List.of(item), Set.of()).getFirst();
    }

    private List<LessonItemResponse> buildItemResponses(List<LessonItem> items, Set<UUID> completedIds) {
        if (items.isEmpty()) {
            return List.of();
        }

        Set<UUID> fileIds = new LinkedHashSet<>();
        Set<UUID> examIds = new LinkedHashSet<>();
        Set<UUID> sessionIds = new LinkedHashSet<>();
        for (LessonItem item : items) {
            if (item.getFileId() != null) {
                fileIds.add(item.getFileId());
            }
            if (item.getContentBlocks() != null) {
                contentBlockService.collectFileIds(item.getContentBlocks(), fileIds);
            }
            if (item.getExamId() != null) {
                examIds.add(item.getExamId());
            }
            if (item.getExamSessionId() != null) {
                sessionIds.add(item.getExamSessionId());
            }
        }

        Map<UUID, String> resolvedUrls = fileIds.isEmpty()
                ? Map.of()
                : fileStorageService.resolvePresignedUrls(fileIds, null);
        Map<UUID, LessonExamBriefResponse> examBriefs = examIds.isEmpty()
                ? Map.of()
                : examRepository.findAllByIdIn(examIds).stream()
                        .collect(Collectors.toMap(
                                Exam::getId,
                                e -> new LessonExamBriefResponse(
                                        e.getId(),
                                        e.getNumericId(),
                                        e.getTitle(),
                                        e.getSubject(),
                                        e.getGrade(),
                                        e.getDurationMinutes(),
                                        e.getTotalQuestions(),
                                        e.getTotalPoints(),
                                        e.getStatus()
                                )
                        ));
        Map<UUID, ExamSessionBrief> sessionBriefs = sessionIds.isEmpty()
                ? Map.of()
                : examSessionAccessProvider.findBriefsByIds(sessionIds);

        List<LessonItemResponse> responses = new ArrayList<>(items.size());
        for (LessonItem item : items) {
            List<ContentBlock> enrichedBlocks = item.getContentBlocks() != null
                    ? contentBlockService.enrichMediaUrls(item.getContentBlocks(), resolvedUrls)
                    : null;
            ExamSessionBrief sb = item.getExamSessionId() != null ? sessionBriefs.get(item.getExamSessionId()) : null;
            LessonExamSessionBriefResponse sessionBriefResp = sb != null
                    ? new LessonExamSessionBriefResponse(
                            sb.id(), sb.numericId(), sb.examId(), sb.title(),
                            sb.openAt(), sb.closeAt(), sb.durationMinutes(), sb.maxAttempts(), sb.status()
                    )
                    : null;
            responses.add(new LessonItemResponse(
                    item.getId(),
                    item.getLessonId(),
                    item.getItemType(),
                    item.getTitle(),
                    item.getOrderIndex(),
                    enrichedBlocks,
                    item.getFileId(),
                    item.getFileId() != null ? resolvedUrls.get(item.getFileId()) : null,
                    item.getExamId(),
                    item.getExamId() != null ? examBriefs.get(item.getExamId()) : null,
                    item.getExamSessionId(),
                    sessionBriefResp,
                    item.getPracticeConfig(),
                    item.isRequired(),
                    completedIds.contains(item.getId()),
                    item.getCreatedAt(),
                    item.getUpdatedAt()
            ));
        }
        return responses;
    }

    private Map<UUID, Integer> loadItemCountsByLessonIds(Collection<UUID> lessonIds) {
        if (lessonIds.isEmpty()) {
            return Map.of();
        }
        return lessonItemRepository
                .findByLessonIdInAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonIds)
                .stream()
                .collect(Collectors.groupingBy(LessonItem::getLessonId, Collectors.collectingAndThen(Collectors.counting(), Long::intValue)));
    }

    private CourseSummaryResponse toCourseSummary(
            Course course,
            String coverUrl,
            int chapterCount,
            int lessonCount,
            int completedLessonCount
    ) {
        int percent = lessonCount > 0 ? Math.round((completedLessonCount * 100.0f) / lessonCount) : 0;
        return new CourseSummaryResponse(
                course.getId(),
                course.getNumericId(),
                course.getClassroomId(),
                course.getTitle(),
                course.getDescription(),
                course.getCoverFileId(),
                coverUrl,
                course.getOrderIndex(),
                course.getStatus(),
                course.getOwnerId(),
                chapterCount,
                lessonCount,
                completedLessonCount,
                percent,
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }

    private CourseChapterResponse toChapterResponse(CourseChapter chapter) {
        return new CourseChapterResponse(
                chapter.getId(),
                chapter.getCourseId(),
                chapter.getTitle(),
                chapter.getDescription(),
                chapter.getOrderIndex(),
                chapter.getStatus(),
                chapter.getCreatedAt(),
                chapter.getUpdatedAt()
        );
    }

    // ---- Lookup & Permission Helpers ----

    private Course findCourseOrThrow(UUID courseId) {
        return courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
    }

    private CourseChapter findChapterOrThrow(UUID courseId, UUID chapterId) {
        return chapterRepository.findByIdAndCourseIdAndStatusNot(chapterId, courseId, CourseChapterStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_CHAPTER_NOT_FOUND));
    }

    private Lesson findLessonOrThrow(UUID lessonId) {
        return lessonRepository.findByIdAndStatusNot(lessonId, LessonStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
    }

    private boolean canManageClassroom(UUID classroomId, UserPrincipal actor) {
        return isAdmin(actor) || classroomMembershipProvider.isTeacherOrOwner(classroomId, actor.getId());
    }

    private void assertCanManageClassroom(UUID classroomId, UserPrincipal actor) {
        if (!canManageClassroom(classroomId, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to manage courses in this classroom");
        }
    }

    private boolean assertCanReadCourse(Course course, UserPrincipal actor) {
        boolean canManage = canManageClassroom(course.getClassroomId(), actor);
        if (canManage) {
            return true;
        }
        if (!classroomMembershipProvider.isActiveMember(course.getClassroomId(), actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have access to this course");
        }
        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw new AppException(ErrorCode.COURSE_NOT_FOUND);
        }
        return false;
    }

    private <T> Map<UUID, T> validateExactReorderIds(
            List<T> existing,
            Function<T, UUID> idExtractor,
            List<UUID> orderedIds,
            String entityLabel
    ) {
        Map<UUID, T> byId = existing.stream().collect(Collectors.toMap(idExtractor, Function.identity()));
        Set<UUID> uniqueInput = new LinkedHashSet<>(orderedIds);
        if (uniqueInput.size() != orderedIds.size()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Duplicate IDs in orderedIds for " + entityLabel);
        }
        if (!uniqueInput.equals(byId.keySet())) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "orderedIds must contain exactly all active " + entityLabel + " IDs"
            );
        }
        return byId;
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ValidatedLessonItem(
            LessonItemType itemType,
            List<ContentBlock> contentBlocks,
            UUID fileId,
            UUID examId,
            UUID examSessionId,
            PracticeItemConfig practiceConfig
    ) {
    }
}

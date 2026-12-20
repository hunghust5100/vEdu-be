package com.edu.exam.course.service;

import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.service.AttemptCompletionHook;
import com.edu.exam.course.entity.LessonItem;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.security.UserPrincipal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Tự động đánh dấu hoàn thành {@code LessonItem} tương ứng khi học sinh nộp bài có gắn {@code lessonId}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CourseAttemptCompletionHook implements AttemptCompletionHook {

    private final LessonItemRepository lessonItemRepository;
    private final LessonProgressService lessonProgressService;

    @Override
    public void onAttemptSubmitted(
            UserPrincipal actor,
            AttemptMode mode,
            UUID examId,
            UUID examSessionId,
            UUID lessonId
    ) {
        if (lessonId == null || actor == null) {
            return;
        }
        List<LessonItem> items = lessonItemRepository
                .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId);
        for (LessonItem item : items) {
            boolean matchesPractice = mode == AttemptMode.PRACTICE
                    && item.getItemType() == LessonItemType.PRACTICE_EXAM
                    && examId != null
                    && examId.equals(item.getExamId());
            boolean matchesSession = mode == AttemptMode.EXAM_SESSION
                    && item.getItemType() == LessonItemType.EXAM_SESSION
                    && examSessionId != null
                    && examSessionId.equals(item.getExamSessionId());
            if (matchesPractice || matchesSession) {
                try {
                    lessonProgressService.completeLessonItem(lessonId, item.getId(), actor);
                } catch (RuntimeException ex) {
                    log.debug("Skipped auto-completing lesson item {} for user {}: {}",
                            item.getId(), actor.getId(), ex.getMessage());
                }
            }
        }
    }
}

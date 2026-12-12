package com.edu.exam.exam.service;

import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.service.QuestionDeletionHook;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.service.QuestionGroupDeletionHook;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Bảo đảm toàn vẹn tham chiếu tầng ứng dụng (No-FK) khi xóa mềm {@code Question} hoặc {@code QuestionGroup}:
 * chặn xóa (409 CONFLICT) nếu đang nằm trong đề thi {@code PUBLISHED}, và dọn liên kết ở đề nháp.
 */
@Component
@RequiredArgsConstructor
public class ExamReferenceDeletionHook implements QuestionDeletionHook, QuestionGroupDeletionHook {

    private final ExamRepository examRepository;
    private final ExamSectionRepository examSectionRepository;
    private final ExamSectionItemRepository examSectionItemRepository;
    private final QuestionGroupItemRepository questionGroupItemRepository;

    @Override
    public void assertCanDeleteQuestion(UUID questionId) {
        Set<UUID> referencingSectionIds = new LinkedHashSet<>();

        for (ExamSectionItem item : examSectionItemRepository.findByQuestionId(questionId)) {
            referencingSectionIds.add(item.getSectionId());
        }

        List<UUID> parentGroupIds = questionGroupItemRepository.findByQuestionId(questionId)
                .stream()
                .map(QuestionGroupItem::getGroupId)
                .distinct()
                .toList();

        if (!parentGroupIds.isEmpty()) {
            for (ExamSectionItem item : examSectionItemRepository.findByQuestionGroupIdIn(parentGroupIds)) {
                referencingSectionIds.add(item.getSectionId());
            }
        }

        if (isUsedInPublishedExam(referencingSectionIds)) {
            throw new AppException(
                    ErrorCode.QUESTION_IN_USE,
                    "Cannot delete question '" + questionId + "' because it is used in a published exam"
            );
        }
    }

    @Override
    public void onQuestionDeleted(UUID questionId) {
        List<ExamSectionItem> directItems = examSectionItemRepository.findByQuestionId(questionId);
        if (!directItems.isEmpty()) {
            examSectionItemRepository.deleteAll(directItems);
        }
    }

    @Override
    public void assertCanDeleteQuestionGroup(UUID questionGroupId) {
        Set<UUID> referencingSectionIds = examSectionItemRepository.findByQuestionGroupId(questionGroupId)
                .stream()
                .map(ExamSectionItem::getSectionId)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        if (isUsedInPublishedExam(referencingSectionIds)) {
            throw new AppException(
                    ErrorCode.QUESTION_GROUP_IN_USE,
                    "Cannot delete question group '" + questionGroupId + "' because it is used in a published exam"
            );
        }
    }

    @Override
    public void onQuestionGroupDeleted(UUID questionGroupId) {
        List<ExamSectionItem> groupItems = examSectionItemRepository.findByQuestionGroupId(questionGroupId);
        if (!groupItems.isEmpty()) {
            examSectionItemRepository.deleteAll(groupItems);
        }
    }

    private boolean isUsedInPublishedExam(Set<UUID> sectionIds) {
        if (sectionIds.isEmpty()) {
            return false;
        }
        List<UUID> examIds = new ArrayList<>();
        for (ExamSection section : examSectionRepository.findAllByIdIn(sectionIds)) {
            examIds.add(section.getExamId());
        }
        if (examIds.isEmpty()) {
            return false;
        }
        return examRepository.existsByIdInAndStatus(examIds, ExamStatus.PUBLISHED);
    }
}

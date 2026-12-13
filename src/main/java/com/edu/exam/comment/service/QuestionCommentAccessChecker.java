package com.edu.exam.comment.service;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.user.entity.UserRole;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền xem và tham gia hỏi đáp trên một câu hỏi cụ thể (No-FK).
 * Cho phép: Admin/EXAM_MANAGE_ALL, chủ sở hữu câu hỏi, câu hỏi ACTIVE+PUBLIC,
 * hoặc câu hỏi đang nằm trong đề thi PUBLISHED+PUBLIC (trực tiếp hoặc qua nhóm câu hỏi).
 */
@Component
@RequiredArgsConstructor
public class QuestionCommentAccessChecker {

    private final QuestionRepository questionRepository;
    private final ExamSectionItemRepository examSectionItemRepository;
    private final QuestionGroupItemRepository questionGroupItemRepository;
    private final ExamSectionRepository examSectionRepository;
    private final ExamRepository examRepository;

    public Question assertCanAccessQuestionForComments(UUID questionId, UserPrincipal actor) {
        Question question = questionRepository.findByIdAndStatusNot(questionId, QuestionStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));

        if (canManageAll(actor) || question.getOwnerId().equals(actor.getId())) {
            return question;
        }
        if (question.getStatus() == QuestionStatus.ACTIVE
                && question.getVisibility() == ContentVisibility.PUBLIC) {
            return question;
        }
        if (isPartOfPublishedPublicExam(questionId)) {
            return question;
        }

        throw new AppException(
                ErrorCode.FORBIDDEN,
                "You do not have permission to access comments on this question"
        );
    }

    private boolean isPartOfPublishedPublicExam(UUID questionId) {
        Set<UUID> sectionIds = new LinkedHashSet<>();
        for (ExamSectionItem item : examSectionItemRepository.findByQuestionId(questionId)) {
            sectionIds.add(item.getSectionId());
        }

        List<UUID> groupIds = questionGroupItemRepository.findByQuestionId(questionId)
                .stream()
                .map(QuestionGroupItem::getGroupId)
                .distinct()
                .toList();
        if (!groupIds.isEmpty()) {
            for (ExamSectionItem item : examSectionItemRepository.findByQuestionGroupIdIn(groupIds)) {
                sectionIds.add(item.getSectionId());
            }
        }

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

        return examRepository.existsByIdInAndStatusAndVisibility(
                examIds,
                ExamStatus.PUBLISHED,
                ContentVisibility.PUBLIC
        );
    }

    public boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }
}

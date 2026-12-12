package com.edu.exam.exam.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamReferenceDeletionHookTest {

    @Mock
    private ExamRepository examRepository;

    @Mock
    private ExamSectionRepository examSectionRepository;

    @Mock
    private ExamSectionItemRepository examSectionItemRepository;

    @Mock
    private QuestionGroupItemRepository questionGroupItemRepository;

    private ExamReferenceDeletionHook hook;

    @BeforeEach
    void setUp() {
        hook = new ExamReferenceDeletionHook(
                examRepository,
                examSectionRepository,
                examSectionItemRepository,
                questionGroupItemRepository
        );
    }

    @Test
    void assertCanDeleteQuestion_throwsConflictWhenUsedInsidePublishedExamGroup() {
        UUID qId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();

        when(examSectionItemRepository.findByQuestionId(qId)).thenReturn(List.of());
        when(questionGroupItemRepository.findByQuestionId(qId)).thenReturn(List.of(
                QuestionGroupItem.builder().groupId(groupId).questionId(qId).orderIndex(0).build()
        ));
        when(examSectionItemRepository.findByQuestionGroupIdIn(List.of(groupId))).thenReturn(List.of(
                ExamSectionItem.builder().sectionId(sectionId).questionGroupId(groupId).build()
        ));
        ExamSection section = ExamSection.builder().examId(examId).orderIndex(0).build();
        section.setId(sectionId);
        when(examSectionRepository.findAllByIdIn(any())).thenReturn(List.of(section));
        when(examRepository.existsByIdInAndStatus(List.of(examId), ExamStatus.PUBLISHED)).thenReturn(true);

        assertThatThrownBy(() -> hook.assertCanDeleteQuestion(qId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_IN_USE);
    }

    @Test
    void assertCanDeleteQuestionGroup_throwsConflictWhenUsedInPublishedExam() {
        UUID groupId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();

        when(examSectionItemRepository.findByQuestionGroupId(groupId)).thenReturn(List.of(
                ExamSectionItem.builder().sectionId(sectionId).questionGroupId(groupId).build()
        ));
        ExamSection section = ExamSection.builder().examId(examId).orderIndex(0).build();
        section.setId(sectionId);
        when(examSectionRepository.findAllByIdIn(any())).thenReturn(List.of(section));
        when(examRepository.existsByIdInAndStatus(List.of(examId), ExamStatus.PUBLISHED)).thenReturn(true);

        assertThatThrownBy(() -> hook.assertCanDeleteQuestionGroup(groupId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_GROUP_IN_USE);
    }

    @Test
    void onQuestionDeleted_removesDraftSectionItems() {
        UUID qId = UUID.randomUUID();
        ExamSectionItem item = ExamSectionItem.builder().sectionId(UUID.randomUUID()).questionId(qId).build();
        when(examSectionItemRepository.findByQuestionId(qId)).thenReturn(List.of(item));

        hook.onQuestionDeleted(qId);

        verify(examSectionItemRepository).deleteAll(eq(List.of(item)));
    }
}

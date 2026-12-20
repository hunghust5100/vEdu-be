package com.edu.exam.examsession.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamSectionItemType;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamSnapshotBuilderTest {

    @Mock private ExamSectionRepository examSectionRepository;
    @Mock private ExamSectionItemRepository examSectionItemRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private QuestionGroupRepository questionGroupRepository;
    @Mock private QuestionGroupItemRepository questionGroupItemRepository;

    @InjectMocks private ExamSnapshotBuilder builder;

    @Test
    void buildSnapshot_buildsImmutableTreeAndCalculatesPoints() {
        UUID examId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID topicId = UUID.randomUUID();

        Exam exam = Exam.builder().numericId(1L).title("Đề thi HK1").durationMinutes(45).build();
        exam.setId(examId);
        ExamSection sec = ExamSection.builder().examId(examId).orderIndex(0).label("Phần I").points(new BigDecimal("2.00")).build();
        sec.setId(sectionId);
        ExamSectionItem item = ExamSectionItem.builder()
                .sectionId(sectionId).orderIndex(0).itemType(ExamSectionItemType.QUESTION)
                .questionId(q1Id).displayNumber("1").build();
        Question q = Question.builder()
                .numericId(10L).type(QuestionType.SINGLE_CHOICE)
                .content(List.of(new ContentBlock.TextBlock("1+1=?")))
                .payload(new QuestionPayload.SingleChoicePayload(
                        List.of(new QuestionOption("A", List.of(new ContentBlock.TextBlock("2")))), true
                ))
                .answer(new QuestionAnswer.SingleChoiceAnswer("A"))
                .topicId(topicId).difficultyLevel(1)
                .build();
        q.setId(q1Id);

        when(examSectionRepository.findByExamIdOrderByOrderIndexAsc(examId)).thenReturn(List.of(sec));
        when(examSectionItemRepository.findBySectionIdInOrderBySectionIdAscOrderIndexAsc(List.of(sectionId))).thenReturn(List.of(item));
        when(questionRepository.findAllByIdInAndStatusNot(any(), org.mockito.ArgumentMatchers.eq(QuestionStatus.DELETED))).thenReturn(List.of(q));

        var snapshot = builder.buildSnapshot(exam);
        assertThat(snapshot.totalQuestions()).isEqualTo(1);
        assertThat(snapshot.totalPoints()).isEqualByComparingTo("2.00");
        var sq = snapshot.sections().getFirst().items().getFirst().question();
        assertThat(sq.topicId()).isEqualTo(topicId);
        assertThat(sq.difficultyLevel()).isEqualTo(1);
        assertThat(sq.answerKey()).isInstanceOf(QuestionAnswer.SingleChoiceAnswer.class);
    }

    @Test
    void buildSnapshot_rejectsEmptyExam() {
        UUID examId = UUID.randomUUID();
        Exam exam = Exam.builder().numericId(2L).title("Empty").build();
        exam.setId(examId);
        when(examSectionRepository.findByExamIdOrderByOrderIndexAsc(examId)).thenReturn(List.of());

        assertThatThrownBy(() -> builder.buildSnapshot(exam))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.EXAM_INVALID_STATE);
    }
}

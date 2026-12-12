package com.edu.exam.question.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.question.service.QuestionDeletionHook;
import com.edu.exam.question.service.QuestionValidator;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuestionServiceImplTest {

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private NumericIdGenerator numericIdGenerator;

    @Mock
    private QuestionDeletionHook deletionHook;

    private QuestionServiceImpl questionService;
    private UserPrincipal teacher;

    @BeforeEach
    void setUp() {
        ContentBlockService contentBlockService = new ContentBlockService(fileStorageService);
        questionService = new QuestionServiceImpl(
                questionRepository,
                new QuestionMapper(contentBlockService),
                new QuestionValidator(contentBlockService),
                contentBlockService,
                numericIdGenerator,
                List.of(deletionHook)
        );

        User user = User.builder()
                .username("teacher")
                .email("teacher@exam.local")
                .passwordHash("hash")
                .fullName("Teacher")
                .role(UserRole.TEACHER)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        teacher = UserPrincipal.from(user);
    }

    @Test
    void createQuestion_allocatesSequentialNumericIdAndPersists() {
        when(numericIdGenerator.nextId(NumericIdSequence.QUESTION)).thenReturn(1L);
        when(questionRepository.save(any(Question.class))).thenAnswer(inv -> {
            Question q = inv.getArgument(0);
            q.setId(UUID.randomUUID());
            q.setVersion(0L);
            return q;
        });

        QuestionResponse response = questionService.createQuestion(
                new CreateQuestionRequest(
                        QuestionType.TRUE_FALSE,
                        List.of(new TextBlock("Hà Nội là thủ đô Việt Nam.")),
                        null,
                        new QuestionAnswer.TrueFalseAnswer(true),
                        null,
                        BigDecimal.ONE,
                        "Địa lý",
                        "12",
                        QuestionDifficulty.RECOGNITION,
                        List.of("dia-ly"),
                        QuestionStatus.ACTIVE,
                        ContentVisibility.PRIVATE,
                        null,
                        null
                ),
                teacher
        );

        assertThat(response.numericId()).isEqualTo(1L);
        assertThat(response.type()).isEqualTo(QuestionType.TRUE_FALSE);
        assertThat(response.ownerId()).isEqualTo(teacher.getId());
    }

    @Test
    void deleteQuestion_invokesHooksAndBlocksWhenInUse() {
        UUID qId = UUID.randomUUID();
        Question existing = Question.builder()
                .numericId(5L)
                .type(QuestionType.TRUE_FALSE)
                .content(List.of(new TextBlock("Test")))
                .payload(new QuestionPayload.TrueFalsePayload("Đúng", "Sai"))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        existing.setId(qId);

        when(questionRepository.findByIdAndStatusNot(qId, QuestionStatus.DELETED)).thenReturn(Optional.of(existing));
        doThrow(new AppException(ErrorCode.QUESTION_IN_USE)).when(deletionHook).assertCanDeleteQuestion(qId);

        assertThatThrownBy(() -> questionService.deleteQuestion(qId, teacher))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_IN_USE);
    }

    @Test
    void deleteQuestion_marksDeletedAndNotifiesHooks() {
        UUID qId = UUID.randomUUID();
        Question existing = Question.builder()
                .numericId(6L)
                .type(QuestionType.TRUE_FALSE)
                .content(List.of(new TextBlock("Test")))
                .payload(new QuestionPayload.TrueFalsePayload("Đúng", "Sai"))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        existing.setId(qId);

        when(questionRepository.findByIdAndStatusNot(qId, QuestionStatus.DELETED)).thenReturn(Optional.of(existing));

        questionService.deleteQuestion(qId, teacher);

        assertThat(existing.getStatus()).isEqualTo(QuestionStatus.DELETED);
        assertThat(existing.getDeletedAt()).isNotNull();
        verify(deletionHook).onQuestionDeleted(qId);
    }
}

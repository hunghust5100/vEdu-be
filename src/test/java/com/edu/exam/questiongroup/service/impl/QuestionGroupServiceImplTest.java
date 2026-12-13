package com.edu.exam.questiongroup.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.question.service.QuestionService;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import com.edu.exam.questiongroup.dto.GroupQuestionInput;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.questiongroup.service.QuestionGroupDeletionHook;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuestionGroupServiceImplTest {

    @Mock
    private QuestionGroupRepository questionGroupRepository;

    @Mock
    private QuestionGroupItemRepository questionGroupItemRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private QuestionService questionService;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private NumericIdGenerator numericIdGenerator;

    @Mock
    private TopicService topicService;

    @Mock
    private QuestionGroupDeletionHook deletionHook;

    private QuestionGroupServiceImpl service;
    private UserPrincipal teacher;

    @BeforeEach
    void setUp() {
        ContentBlockService contentBlockService = new ContentBlockService(fileStorageService);
        service = new QuestionGroupServiceImpl(
                questionGroupRepository,
                questionGroupItemRepository,
                questionRepository,
                questionService,
                new QuestionMapper(contentBlockService),
                contentBlockService,
                numericIdGenerator,
                topicService,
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
    void createQuestionGroup_supportsBothExistingAndInlineNewQuestions() {
        UUID groupId = UUID.randomUUID();
        UUID existingQId = UUID.randomUUID();
        UUID newQId = UUID.randomUUID();

        Question existingQ = Question.builder()
                .numericId(10L)
                .type(QuestionType.TRUE_FALSE)
                .content(List.of(new TextBlock("Existing question")))
                .payload(new QuestionPayload.TrueFalsePayload("Đúng", "Sai"))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        existingQ.setId(existingQId);

        Question createdQ = Question.builder()
                .numericId(11L)
                .type(QuestionType.SHORT_ANSWER)
                .content(List.of(new TextBlock("Inline new question")))
                .payload(new QuestionPayload.ShortAnswerPayload(false, true, null, null))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        createdQ.setId(newQId);

        List<QuestionGroupItem> savedItems = new ArrayList<>();
        when(numericIdGenerator.nextId(NumericIdSequence.QUESTION_GROUP)).thenReturn(1L);
        when(questionGroupRepository.save(any(QuestionGroup.class))).thenAnswer(inv -> {
            QuestionGroup g = inv.getArgument(0);
            g.setId(groupId);
            g.setVersion(0L);
            return g;
        });
        when(questionService.getAccessibleQuestionEntity(existingQId, teacher)).thenReturn(existingQ);
        when(questionService.createQuestionEntity(any(CreateQuestionRequest.class), eq(teacher))).thenReturn(createdQ);
        when(questionGroupItemRepository.saveAll(any())).thenAnswer(inv -> {
            List<QuestionGroupItem> list = inv.getArgument(0);
            for (QuestionGroupItem item : list) {
                item.setId(UUID.randomUUID());
                savedItems.add(item);
            }
            return list;
        });
        when(questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(groupId))
                .thenAnswer(inv -> List.copyOf(savedItems));
        when(questionRepository.findAllByIdInAndStatusNot(any(), eq(QuestionStatus.DELETED)))
                .thenReturn(List.of(existingQ, createdQ));

        CreateQuestionRequest inlineReq = new CreateQuestionRequest(
                QuestionType.SHORT_ANSWER,
                List.of(new TextBlock("Inline new question")),
                null, null, null, BigDecimal.ONE, null, null, null, null, null, null, null, null, null
        );

        QuestionGroupResponse response = service.createQuestionGroup(
                new CreateQuestionGroupRequest(
                        "Câu 1-2",
                        "Đọc hiểu",
                        List.of(new TextBlock("Đọc đoạn văn sau...")),
                        BigDecimal.TWO,
                        "Tiếng Anh",
                        "12",
                        null,
                        List.of("reading"),
                        QuestionGroupStatus.ACTIVE,
                        ContentVisibility.PRIVATE,
                        null,
                        List.of(
                                new GroupQuestionInput(existingQId, null, new BigDecimal("0.5")),
                                new GroupQuestionInput(null, inlineReq, new BigDecimal("0.5"))
                        )
                ),
                teacher
        );

        assertThat(response.numericId()).isEqualTo(1L);
        assertThat(response.questions()).hasSize(2);
        assertThat(response.questions().get(0).question().numericId()).isEqualTo(10L);
        assertThat(response.questions().get(1).question().numericId()).isEqualTo(11L);
        verify(questionService).createQuestionEntity(inlineReq, teacher);
    }

    @Test
    void createQuestionGroup_rejectsInputWithBothQuestionIdAndNewQuestion() {
        when(numericIdGenerator.nextId(NumericIdSequence.QUESTION_GROUP)).thenReturn(2L);
        when(questionGroupRepository.save(any(QuestionGroup.class))).thenAnswer(inv -> {
            QuestionGroup g = inv.getArgument(0);
            g.setId(UUID.randomUUID());
            return g;
        });
        when(questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(any())).thenReturn(List.of());

        CreateQuestionRequest inlineReq = new CreateQuestionRequest(
                QuestionType.TRUE_FALSE,
                List.of(new TextBlock("Inline")),
                null, null, null, null, null, null, null, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> service.createQuestionGroup(
                new CreateQuestionGroupRequest(
                        null, "Bad", List.of(new TextBlock("Intro")),
                        null, null, null, null, null, null, null, null,
                        List.of(new GroupQuestionInput(UUID.randomUUID(), inlineReq, null))
                ),
                teacher
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_GROUP_INVALID);
    }
}

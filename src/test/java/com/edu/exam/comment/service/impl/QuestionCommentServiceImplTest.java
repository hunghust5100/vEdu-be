package com.edu.exam.comment.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.comment.dto.CreateQuestionCommentRequest;
import com.edu.exam.comment.dto.QuestionCommentResponse;
import com.edu.exam.comment.dto.ToggleCommentFlagRequest;
import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.comment.entity.QuestionComment;
import com.edu.exam.comment.repository.QuestionCommentRepository;
import com.edu.exam.comment.service.QuestionCommentAccessChecker;
import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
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
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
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
class QuestionCommentServiceImplTest {

    @Mock
    private QuestionCommentRepository commentRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private ExamSectionItemRepository examSectionItemRepository;
    @Mock
    private QuestionGroupItemRepository questionGroupItemRepository;
    @Mock
    private ExamSectionRepository examSectionRepository;
    @Mock
    private ExamRepository examRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private TopicService topicService;

    private QuestionCommentServiceImpl commentService;
    private User studentUser;
    private User teacherUser;
    private UserPrincipal student;
    private UserPrincipal teacher;

    @BeforeEach
    void setUp() {
        ContentBlockService contentBlockService = new ContentBlockService(fileStorageService);
        QuestionCommentAccessChecker accessChecker = new QuestionCommentAccessChecker(
                questionRepository,
                examSectionItemRepository,
                questionGroupItemRepository,
                examSectionRepository,
                examRepository
        );
        commentService = new QuestionCommentServiceImpl(
                commentRepository,
                accessChecker,
                questionRepository,
                userRepository,
                contentBlockService,
                topicService
        );

        studentUser = User.builder()
                .username("student")
                .email("student@exam.local")
                .passwordHash("hash")
                .fullName("Nguyễn Học Sinh")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        studentUser.setId(UUID.randomUUID());
        student = UserPrincipal.from(studentUser);

        teacherUser = User.builder()
                .username("teacher")
                .email("teacher@exam.local")
                .passwordHash("hash")
                .fullName("Thầy Giáo A")
                .role(UserRole.TEACHER)
                .status(UserStatus.ACTIVE)
                .build();
        teacherUser.setId(UUID.randomUUID());
        teacher = UserPrincipal.from(teacherUser);
    }

    @Test
    void studentCanCommentWithImageOnPrivateQuestionInsidePublishedPublicExam() {
        UUID questionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID imageFileId = UUID.randomUUID();

        Question question = Question.builder()
                .numericId(10L)
                .type(QuestionType.SHORT_ANSWER)
                .content(List.of(new TextBlock("Giải phương trình...")))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacherUser.getId())
                .build();
        question.setId(questionId);

        ExamSectionItem item = ExamSectionItem.builder().sectionId(sectionId).questionId(questionId).build();
        ExamSection section = ExamSection.builder().examId(examId).build();
        section.setId(sectionId);

        when(questionRepository.findByIdAndStatusNot(questionId, QuestionStatus.DELETED))
                .thenReturn(Optional.of(question));
        when(examSectionItemRepository.findByQuestionId(questionId)).thenReturn(List.of(item));
        when(questionGroupItemRepository.findByQuestionId(questionId)).thenReturn(List.of());
        when(examSectionRepository.findAllByIdIn(any())).thenReturn(List.of(section));
        when(examRepository.existsByIdInAndStatusAndVisibility(
                List.of(examId), ExamStatus.PUBLISHED, ContentVisibility.PUBLIC
        )).thenReturn(true);

        when(fileStorageService.resolvePresignedUrls(any(), eq(null)))
                .thenReturn(Map.of(imageFileId, "http://minio/comment-img.png"));
        when(userRepository.findAllById(any())).thenReturn(List.of(studentUser));
        when(commentRepository.save(any(QuestionComment.class))).thenAnswer(inv -> {
            QuestionComment c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            c.setVersion(0L);
            return c;
        });

        QuestionCommentResponse created = commentService.createComment(
                questionId,
                new CreateQuestionCommentRequest(
                        null,
                        "Em giải ra bước này bị vướng ạ, thầy xem giúp em ảnh nháp nhé!",
                        List.of(new ImageBlock(imageFileId, null, null, "Nháp", null, null, null)),
                        null,
                        null
                ),
                student
        );

        assertThat(created.author().role()).isEqualTo(UserRole.STUDENT);
        assertThat(created.officialAnswer()).isFalse();
        assertThat(created.attachments()).hasSize(1);
        assertThat(((ImageBlock) created.attachments().getFirst()).resolvedUrl())
                .isEqualTo("http://minio/comment-img.png");
    }

    @Test
    void teacherReplyDefaultsOfficialAndMarksThreadResolvedAndNormalizesNestedReply() {
        UUID questionId = UUID.randomUUID();
        UUID rootId = UUID.randomUUID();
        UUID nestedReplyId = UUID.randomUUID();

        Question question = Question.builder()
                .numericId(11L)
                .type(QuestionType.TRUE_FALSE)
                .content(List.of(new TextBlock("Câu hỏi")))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PUBLIC)
                .ownerId(teacherUser.getId())
                .build();
        question.setId(questionId);

        QuestionComment root = QuestionComment.builder()
                .questionId(questionId)
                .parentId(null)
                .authorId(studentUser.getId())
                .authorRole(UserRole.STUDENT)
                .content("Tại sao đáp án là B?")
                .status(CommentStatus.ACTIVE)
                .replyCount(1)
                .build();
        root.setId(rootId);

        QuestionComment nested = QuestionComment.builder()
                .questionId(questionId)
                .parentId(rootId)
                .authorId(studentUser.getId())
                .authorRole(UserRole.STUDENT)
                .content("Em cũng thắc mắc ý đó")
                .status(CommentStatus.ACTIVE)
                .build();
        nested.setId(nestedReplyId);

        when(questionRepository.findByIdAndStatusNot(questionId, QuestionStatus.DELETED))
                .thenReturn(Optional.of(question));
        when(commentRepository.findByIdAndQuestionIdAndStatusNot(nestedReplyId, questionId, CommentStatus.DELETED))
                .thenReturn(Optional.of(nested));
        when(commentRepository.findByIdAndQuestionIdAndStatusNot(rootId, questionId, CommentStatus.DELETED))
                .thenReturn(Optional.of(root));
        when(userRepository.findAllById(any())).thenReturn(List.of(teacherUser));
        when(commentRepository.save(any(QuestionComment.class))).thenAnswer(inv -> {
            QuestionComment c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(UUID.randomUUID());
            }
            return c;
        });

        QuestionCommentResponse teacherReply = commentService.createComment(
                questionId,
                new CreateQuestionCommentRequest(
                        nestedReplyId,
                        "Vì bước 2 sử dụng bất đẳng thức Cauchy em nhé!",
                        null,
                        null,
                        null
                ),
                teacher
        );

        assertThat(teacherReply.parentId()).isEqualTo(rootId);
        assertThat(teacherReply.officialAnswer()).isTrue();
        assertThat(root.isResolved()).isTrue();
        assertThat(root.getReplyCount()).isEqualTo(2);
    }

    @Test
    void studentCannotMarkOfficialOrPinAndRejectsMoreThanFiveImages() {
        UUID questionId = UUID.randomUUID();
        Question question = Question.builder()
                .numericId(12L)
                .type(QuestionType.TRUE_FALSE)
                .content(List.of(new TextBlock("Câu hỏi")))
                .status(QuestionStatus.ACTIVE)
                .visibility(ContentVisibility.PUBLIC)
                .ownerId(teacherUser.getId())
                .build();
        question.setId(questionId);

        when(questionRepository.findByIdAndStatusNot(questionId, QuestionStatus.DELETED))
                .thenReturn(Optional.of(question));

        List<ImageBlock> sixImages = List.of(
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null),
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null),
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null),
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null),
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null),
                new ImageBlock(UUID.randomUUID(), null, null, null, null, null, null)
        );
        assertThatThrownBy(() -> commentService.createComment(
                questionId,
                new CreateQuestionCommentRequest(null, "Quá nhiều ảnh", List.copyOf(sixImages), null, null),
                student
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONTENT_INVALID);

        assertThatThrownBy(() -> commentService.createComment(
                questionId,
                new CreateQuestionCommentRequest(null, "Tự đánh dấu", null, true, null),
                student
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        UUID rootId = UUID.randomUUID();
        assertThatThrownBy(() -> commentService.togglePin(
                questionId, rootId, new ToggleCommentFlagRequest(true), student
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Author deletes a reply -> root replyCount decrements
        UUID replyId = UUID.randomUUID();
        QuestionComment reply = QuestionComment.builder()
                .questionId(questionId)
                .parentId(rootId)
                .authorId(studentUser.getId())
                .authorRole(UserRole.STUDENT)
                .content("Delete me")
                .status(CommentStatus.ACTIVE)
                .build();
        reply.setId(replyId);
        QuestionComment root = QuestionComment.builder()
                .questionId(questionId)
                .parentId(null)
                .authorId(studentUser.getId())
                .authorRole(UserRole.STUDENT)
                .content("Root")
                .replyCount(2)
                .status(CommentStatus.ACTIVE)
                .build();
        root.setId(rootId);

        when(commentRepository.findByIdAndQuestionIdAndStatusNot(replyId, questionId, CommentStatus.DELETED))
                .thenReturn(Optional.of(reply));
        when(commentRepository.findByIdAndQuestionIdAndStatusNot(rootId, questionId, CommentStatus.DELETED))
                .thenReturn(Optional.of(root));

        commentService.deleteComment(questionId, replyId, student);
        assertThat(reply.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(root.getReplyCount()).isEqualTo(1);
        verify(commentRepository).save(root);
    }
}

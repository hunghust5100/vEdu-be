package com.edu.exam.topic.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.CreateTopicRequest;
import com.edu.exam.topic.dto.TopicResponse;
import com.edu.exam.topic.dto.UpdateTopicRequest;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.entity.TopicStatus;
import com.edu.exam.topic.repository.TopicRepository;
import com.edu.exam.topic.service.TopicDeletionHook;
import com.edu.exam.topic.service.TopicQuestionCountProvider;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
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
class TopicServiceImplTest {

    @Mock
    private TopicRepository topicRepository;

    @Mock
    private TopicDeletionHook deletionHook;

    @Mock
    private TopicQuestionCountProvider countProvider;

    private TopicServiceImpl topicService;
    private UserPrincipal admin;

    @BeforeEach
    void setUp() {
        topicService = new TopicServiceImpl(
                topicRepository,
                List.of(deletionHook),
                List.of(countProvider)
        );
        User user = User.builder()
                .username("admin")
                .email("admin@exam.local")
                .passwordHash("hash")
                .fullName("Admin")
                .role(UserRole.ADMIN)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        admin = UserPrincipal.from(user);
    }

    @Test
    void createTopic_buildsCompositeFullPathAndAutoGeneratesCode() {
        UUID parentId = UUID.randomUUID();
        Topic parent = Topic.builder()
                .code("THPT_TOAN_HAM_SO")
                .educationLevel(EducationLevel.THPT)
                .subject("Toán")
                .name("Hàm số")
                .depth(0)
                .fullPath("THPT / Toán / Hàm số")
                .status(TopicStatus.ACTIVE)
                .ownerId(admin.getId())
                .build();
        parent.setId(parentId);

        when(topicRepository.findByIdAndStatusNot(parentId, TopicStatus.DELETED)).thenReturn(Optional.of(parent));
        when(topicRepository.findByParentIdAndStatusNot(parentId, TopicStatus.DELETED)).thenReturn(List.of());
        when(topicRepository.existsByCodeIgnoreCaseAndStatusNot("THPT_TOAN_CUC_TRI_HAM_SO", TopicStatus.DELETED))
                .thenReturn(false);
        when(topicRepository.save(any(Topic.class))).thenAnswer(inv -> {
            Topic t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            t.setVersion(0L);
            return t;
        });

        TopicResponse created = topicService.createTopic(
                new CreateTopicRequest(
                        null,
                        EducationLevel.THPT,
                        "Toán",
                        "Cực trị hàm số",
                        parentId,
                        "Tìm cực trị",
                        1,
                        null
                ),
                admin
        );

        assertThat(created.code()).isEqualTo("THPT_TOAN_CUC_TRI_HAM_SO");
        assertThat(created.depth()).isEqualTo(1);
        assertThat(created.fullPath()).isEqualTo("THPT / Toán / Hàm số / Cực trị hàm số");
        assertThat(created.educationLevelLabel()).isEqualTo("THPT");

        // Also test University topic creation
        when(topicRepository.findByEducationLevelAndParentIdIsNullAndStatusNot(
                EducationLevel.DAI_HOC, TopicStatus.DELETED
        )).thenReturn(List.of());
        when(topicRepository.existsByCodeIgnoreCaseAndStatusNot(
                "DAI_HOC_GIAI_TICH_1_TICH_PHAN_SUY_RONG", TopicStatus.DELETED
        )).thenReturn(false);

        TopicResponse uniTopic = topicService.createTopic(
                new CreateTopicRequest(
                        null,
                        EducationLevel.DAI_HOC,
                        "Giải tích 1",
                        "Tích phân suy rộng",
                        null,
                        null,
                        0,
                        TopicStatus.ACTIVE
                ),
                admin
        );
        assertThat(uniTopic.fullPath()).isEqualTo("Đại học / Giải tích 1 / Tích phân suy rộng");
    }

    @Test
    void updateTopic_cascadesFullPathToDescendantsAndRejectsCycle() {
        UUID rootId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();

        Topic root = Topic.builder()
                .code("THPT_TOAN_HAM_SO")
                .educationLevel(EducationLevel.THPT)
                .subject("Toán")
                .name("Hàm số")
                .depth(0)
                .fullPath("THPT / Toán / Hàm số")
                .status(TopicStatus.ACTIVE)
                .ownerId(admin.getId())
                .build();
        root.setId(rootId);

        Topic child = Topic.builder()
                .code("THPT_TOAN_CUC_TRI")
                .educationLevel(EducationLevel.THPT)
                .subject("Toán")
                .name("Cực trị")
                .parentId(rootId)
                .depth(1)
                .fullPath("THPT / Toán / Hàm số / Cực trị")
                .status(TopicStatus.ACTIVE)
                .ownerId(admin.getId())
                .build();
        child.setId(childId);

        when(topicRepository.findByIdAndStatusNot(rootId, TopicStatus.DELETED)).thenReturn(Optional.of(root));
        when(topicRepository.findByEducationLevelAndParentIdIsNullAndStatusNot(
                EducationLevel.THPT, TopicStatus.DELETED
        )).thenReturn(List.of(root));
        when(topicRepository.findByParentIdAndStatusNot(rootId, TopicStatus.DELETED)).thenReturn(List.of(child));
        when(topicRepository.findByParentIdAndStatusNot(childId, TopicStatus.DELETED)).thenReturn(List.of());
        when(topicRepository.save(any(Topic.class))).thenAnswer(inv -> inv.getArgument(0));
        when(countProvider.countActiveQuestionsByTopicIds(List.of(rootId))).thenReturn(Map.of(rootId, 3L));

        TopicResponse updated = topicService.updateTopic(
                rootId,
                new UpdateTopicRequest(
                        null, EducationLevel.THPT, "Toán học", "Ứng dụng đạo hàm",
                        null, null, 0, TopicStatus.ACTIVE
                ),
                admin
        );

        assertThat(updated.fullPath()).isEqualTo("THPT / Toán học / Ứng dụng đạo hàm");
        assertThat(updated.questionCount()).isEqualTo(3L);
        assertThat(child.getFullPath()).isEqualTo("THPT / Toán học / Ứng dụng đạo hàm / Cực trị");
        assertThat(child.getSubject()).isEqualTo("Toán học");

        // Moving root under its own child must throw TOPIC_INVALID_HIERARCHY
        when(topicRepository.findByIdAndStatusNot(childId, TopicStatus.DELETED)).thenReturn(Optional.of(child));
        when(topicRepository.findSubtreeIdsWithDepth(rootId)).thenReturn(List.of(
                new Object[]{rootId, 0},
                new Object[]{childId, 1}
        ));
        assertThatThrownBy(() -> topicService.updateTopic(
                rootId,
                new UpdateTopicRequest(
                        null, EducationLevel.THPT, "Toán học", "Ứng dụng đạo hàm",
                        childId, null, 0, TopicStatus.ACTIVE
                ),
                admin
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.TOPIC_INVALID_HIERARCHY);
    }

    @Test
    void deleteTopic_blocksWhenReferencedByHookAndSoftDeletesWhenUnused() {
        UUID topicId = UUID.randomUUID();
        Topic topic = Topic.builder()
                .code("THPT_LY_SONG")
                .educationLevel(EducationLevel.THPT)
                .subject("Vật lý")
                .name("Sóng cơ")
                .fullPath("THPT / Vật lý / Sóng cơ")
                .status(TopicStatus.ACTIVE)
                .ownerId(admin.getId())
                .build();
        topic.setId(topicId);

        when(topicRepository.findByIdAndStatusNot(topicId, TopicStatus.DELETED)).thenReturn(Optional.of(topic));
        when(topicRepository.existsByParentIdAndStatusNot(topicId, TopicStatus.DELETED)).thenReturn(false);
        doThrow(new AppException(ErrorCode.TOPIC_IN_USE)).when(deletionHook).assertCanDeleteTopic(topicId);

        assertThatThrownBy(() -> topicService.deleteTopic(topicId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.TOPIC_IN_USE);

        // When unused, succeeds
        TopicServiceImpl cleanService = new TopicServiceImpl(topicRepository, List.of(), List.of());
        cleanService.deleteTopic(topicId);

        assertThat(topic.getStatus()).isEqualTo(TopicStatus.DELETED);
        assertThat(topic.getDeletedAt()).isNotNull();
        verify(topicRepository).save(topic);
    }
}

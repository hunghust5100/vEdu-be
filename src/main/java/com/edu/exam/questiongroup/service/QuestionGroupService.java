package com.edu.exam.questiongroup.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.questiongroup.dto.AddGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupSummaryResponse;
import com.edu.exam.questiongroup.dto.ReorderGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.UpdateQuestionGroupRequest;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.entity.EducationLevel;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ quản lý Ngân hàng Nhóm câu hỏi (hỗ trợ gắn câu hỏi có sẵn hoặc tạo mới inline).
 */
public interface QuestionGroupService {

    QuestionGroupResponse createQuestionGroup(CreateQuestionGroupRequest request, UserPrincipal actor);

    /**
     * Hàm nội bộ dùng khi tạo mới Nhóm câu hỏi inline ngay lúc soạn Đề thi trong cùng transaction.
     */
    QuestionGroup createQuestionGroupEntity(CreateQuestionGroupRequest request, UserPrincipal actor);

    QuestionGroupResponse getQuestionGroupById(UUID id, boolean resolveMediaUrls, UserPrincipal actor);

    QuestionGroupResponse getQuestionGroupByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor);

    PageResponse<QuestionGroupSummaryResponse> searchQuestionGroups(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionGroupStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            Pageable pageable,
            UserPrincipal actor
    );

    PageResponse<QuestionGroupResponse> searchQuestionGroupsDetailed(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionGroupStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            boolean resolveMediaUrls,
            Pageable pageable,
            UserPrincipal actor
    );

    QuestionGroupResponse updateQuestionGroup(UUID id, UpdateQuestionGroupRequest request, UserPrincipal actor);

    QuestionGroupResponse addQuestionsToGroup(UUID groupId, AddGroupQuestionsRequest request, UserPrincipal actor);

    QuestionGroupResponse reorderGroupQuestions(UUID groupId, ReorderGroupQuestionsRequest request, UserPrincipal actor);

    QuestionGroupResponse removeQuestionFromGroup(UUID groupId, UUID questionId, UserPrincipal actor);

    void deleteQuestionGroup(UUID id, UserPrincipal actor);

    /**
     * Kiểm tra nhóm câu hỏi tồn tại (chưa bị xóa) và {@code actor} có quyền sử dụng để gắn vào đề thi.
     */
    QuestionGroup getAccessibleQuestionGroupEntity(UUID id, UserPrincipal actor);
}

package com.edu.exam.topic.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.CreateTopicRequest;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.dto.TopicResponse;
import com.edu.exam.topic.dto.TopicTreeNodeResponse;
import com.edu.exam.topic.dto.UpdateTopicRequest;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.entity.TopicStatus;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ quản lý danh mục Topic phân tầng (Cấp học + Môn học + Chuyên đề / Dạng bài, No-FK).
 */
public interface TopicService {

    TopicResponse createTopic(CreateTopicRequest request, UserPrincipal actor);

    TopicResponse updateTopic(UUID id, UpdateTopicRequest request, UserPrincipal actor);

    TopicResponse getTopicById(UUID id);

    PageResponse<TopicResponse> searchTopics(
            String keyword,
            EducationLevel educationLevel,
            String subject,
            UUID parentId,
            Boolean rootOnly,
            TopicStatus status,
            Pageable pageable
    );

    List<TopicTreeNodeResponse> getTopicTree(
            EducationLevel educationLevel,
            String subject,
            boolean includeArchived
    );

    List<String> listSubjects(EducationLevel educationLevel);

    void deleteTopic(UUID id);

    /**
     * Kiểm tra {@code topicId} tồn tại và đang {@code ACTIVE} để gắn vào câu hỏi hoặc nhóm câu hỏi.
     */
    Topic requireActiveTopic(UUID topicId);

    /**
     * Nạp hàng loạt thông tin tóm tắt {@link TopicBriefResponse} cho danh sách {@code topicIds}.
     */
    Map<UUID, TopicBriefResponse> findBriefsByIds(Collection<UUID> topicIds);

    /**
     * Trả về {@code topicId} cùng toàn bộ ID của các topic con/cháu chưa bị xóa (dùng khi lọc câu hỏi theo nhánh).
     */
    Set<UUID> resolveDescendantIds(UUID topicId);

    /**
     * Trả về toàn bộ ID topic chưa bị xóa thuộc một cấp học.
     */
    Set<UUID> findTopicIdsByEducationLevel(EducationLevel educationLevel);
}

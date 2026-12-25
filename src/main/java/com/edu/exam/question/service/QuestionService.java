package com.edu.exam.question.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import com.edu.exam.question.dto.UpdateQuestionRequest;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.entity.EducationLevel;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ quản lý Ngân hàng Câu hỏi (7 loại câu hỏi, tra cứu theo UUID và {@code numericId}).
 */
public interface QuestionService {

    QuestionResponse createQuestion(CreateQuestionRequest request, UserPrincipal actor);

    /**
     * Hàm nội bộ dùng khi tạo câu hỏi mới inline lúc soạn Nhóm câu hỏi hoặc Đề thi trong cùng transaction.
     */
    Question createQuestionEntity(CreateQuestionRequest request, UserPrincipal actor);

    QuestionResponse getQuestionById(UUID id, boolean resolveMediaUrls, UserPrincipal actor);

    QuestionResponse getQuestionByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor);

    PageResponse<QuestionSummaryResponse> searchQuestions(
            String keyword,
            Long numericId,
            QuestionType type,
            String subject,
            String grade,
            QuestionDifficulty difficulty,
            Integer difficultyLevel,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            Pageable pageable,
            UserPrincipal actor
    );

    PageResponse<QuestionResponse> searchQuestionsDetailed(
            String keyword,
            Long numericId,
            QuestionType type,
            String subject,
            String grade,
            QuestionDifficulty difficulty,
            Integer difficultyLevel,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            boolean resolveMediaUrls,
            Pageable pageable,
            UserPrincipal actor
    );

    QuestionResponse updateQuestion(UUID id, UpdateQuestionRequest request, UserPrincipal actor);

    QuestionResponse cloneQuestion(UUID id, UserPrincipal actor);

    void deleteQuestion(UUID id, UserPrincipal actor);

    /**
     * Kiểm tra câu hỏi tồn tại (chưa bị xóa) và {@code actor} có quyền đọc/sử dụng để gắn vào nhóm hoặc đề thi.
     */
    Question getAccessibleQuestionEntity(UUID id, UserPrincipal actor);
}

package com.edu.exam.matrix.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.dto.CreateExamMatrixRequest;
import com.edu.exam.matrix.dto.ExamMatrixResponse;
import com.edu.exam.matrix.dto.ExamMatrixSummaryResponse;
import com.edu.exam.matrix.dto.GeneratedExamFromMatrixResponse;
import com.edu.exam.matrix.dto.GenerateFromInlineMatrixRequest;
import com.edu.exam.matrix.dto.GenerateFromSavedMatrixRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityResponse;
import com.edu.exam.matrix.dto.MatrixBankSummaryResponse;
import com.edu.exam.matrix.dto.MatrixPreviewResponse;
import com.edu.exam.matrix.dto.UpdateExamMatrixRequest;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ Quản lý Mẫu Ma trận & Sinh Đề thi từ Ngân hàng Câu hỏi.
 */
public interface ExamMatrixService {

    ExamMatrixResponse createMatrix(CreateExamMatrixRequest request, UserPrincipal actor);

    PageResponse<ExamMatrixSummaryResponse> searchMatrices(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            ExamMatrixStatus status,
            ContentVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    ExamMatrixResponse getMatrixById(UUID id, boolean resolveMediaUrls, UserPrincipal actor);

    ExamMatrixResponse getMatrixByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor);

    ExamMatrixResponse updateMatrix(UUID id, UpdateExamMatrixRequest request, UserPrincipal actor);

    ExamMatrixResponse cloneMatrix(UUID id, UserPrincipal actor);

    void deleteMatrix(UUID id, UserPrincipal actor);

    MatrixBankSummaryResponse getBankSummary(
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            MatrixVisibilityScope visibilityScope,
            UserPrincipal actor
    );

    MatrixAvailabilityResponse checkSavedMatrixAvailability(
            UUID id,
            MatrixVisibilityScope visibilityScope,
            UserPrincipal actor
    );

    MatrixAvailabilityResponse checkInlineMatrixAvailability(
            MatrixAvailabilityRequest request,
            UserPrincipal actor
    );

    MatrixPreviewResponse previewSavedMatrix(
            UUID id,
            GenerateFromSavedMatrixRequest request,
            UserPrincipal actor
    );

    MatrixPreviewResponse previewInlineMatrix(
            MatrixAvailabilityRequest request,
            UserPrincipal actor
    );

    GeneratedExamFromMatrixResponse generateFromSavedMatrix(
            UUID id,
            GenerateFromSavedMatrixRequest request,
            UserPrincipal actor
    );

    GeneratedExamFromMatrixResponse generateFromInlineMatrix(
            GenerateFromInlineMatrixRequest request,
            UserPrincipal actor
    );
}

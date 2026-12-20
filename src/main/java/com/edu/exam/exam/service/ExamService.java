package com.edu.exam.exam.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.dto.AddExamSectionItemsBatchRequest;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.CreateExamSectionRequest;
import com.edu.exam.exam.dto.ExamDetailResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamSectionDetailResponse;
import com.edu.exam.exam.dto.ExamSectionItemInput;
import com.edu.exam.exam.dto.ExamSummaryResponse;
import com.edu.exam.exam.dto.ReorderExamSectionItemsRequest;
import com.edu.exam.exam.dto.ReorderExamSectionsRequest;
import com.edu.exam.exam.dto.UpdateExamRequest;
import com.edu.exam.exam.dto.UpdateExamSectionRequest;
import com.edu.exam.exam.dto.UpdateExamStatusRequest;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ quản lý Đề thi, Thành phần đề thi và sắp xếp câu hỏi lẻ / nhóm câu hỏi (Dual-Mode).
 */
public interface ExamService {

    ExamFullResponse createExam(CreateExamRequest request, UserPrincipal actor);

    ExamFullResponse createExamFromMatrix(CreateExamRequest request, UUID sourceMatrixId, UserPrincipal actor);

    PageResponse<ExamSummaryResponse> searchExams(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            String examCode,
            String schoolYear,
            ExamStatus status,
            ContentVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    ExamDetailResponse getExamById(UUID id, boolean resolveMediaUrls, UserPrincipal actor);

    ExamDetailResponse getExamByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor);

    ExamFullResponse getExamFull(UUID id, boolean resolveMediaUrls, UserPrincipal actor);

    ExamDetailResponse updateExam(UUID id, UpdateExamRequest request, UserPrincipal actor);

    ExamDetailResponse updateExamStatus(UUID id, UpdateExamStatusRequest request, UserPrincipal actor);

    ExamFullResponse cloneExam(UUID id, UserPrincipal actor);

    void deleteExam(UUID id, UserPrincipal actor);

    ExamSectionDetailResponse addSection(UUID examId, CreateExamSectionRequest request, UserPrincipal actor);

    ExamSectionDetailResponse updateSection(
            UUID examId,
            UUID sectionId,
            UpdateExamSectionRequest request,
            UserPrincipal actor
    );

    ExamDetailResponse reorderSections(UUID examId, ReorderExamSectionsRequest request, UserPrincipal actor);

    void deleteSection(UUID examId, UUID sectionId, UserPrincipal actor);

    ExamSectionDetailResponse addItemToSection(
            UUID examId,
            UUID sectionId,
            ExamSectionItemInput input,
            UserPrincipal actor
    );

    ExamSectionDetailResponse addItemsBatchToSection(
            UUID examId,
            UUID sectionId,
            AddExamSectionItemsBatchRequest request,
            UserPrincipal actor
    );

    ExamSectionDetailResponse reorderSectionItems(
            UUID examId,
            UUID sectionId,
            ReorderExamSectionItemsRequest request,
            UserPrincipal actor
    );

    void removeItemFromSection(UUID examId, UUID sectionId, UUID itemId, UserPrincipal actor);
}

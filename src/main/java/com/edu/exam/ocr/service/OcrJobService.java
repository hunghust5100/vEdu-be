package com.edu.exam.ocr.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.ocr.client.dto.AiCatalogOptionResponse;
import com.edu.exam.ocr.client.dto.AiCatalogServiceResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobLogResponse;
import com.edu.exam.ocr.dto.CreateOcrJobRequest;
import com.edu.exam.ocr.dto.ImportOcrExamRequest;
import com.edu.exam.ocr.dto.OcrJobResponse;
import com.edu.exam.ocr.dto.OcrJobSummaryResponse;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.security.UserPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

/**
 * Hợp đồng dịch vụ điều phối OCR giữa {@code backend-service}, MinIO/S3 và {@code ai-service}.
 */
public interface OcrJobService {

    AiCatalogServiceResponse getOcrCatalog();

    List<AiCatalogOptionResponse> listAvailableConfigs();

    OcrJobResponse submitOcrJob(CreateOcrJobRequest request, UserPrincipal actor);

    OcrJobResponse uploadAndSubmitOcrJob(
            MultipartFile file,
            String configCode,
            boolean sync,
            boolean autoImport,
            UserPrincipal actor
    );

    OcrJobResponse getOcrJob(UUID id, UserPrincipal actor);

    List<AiServiceJobLogResponse> getOcrJobLogs(UUID id, Integer limit, UserPrincipal actor);

    PageResponse<OcrJobSummaryResponse> searchOcrJobs(
            String keyword,
            OcrJobStatus status,
            UUID sourceFileId,
            Boolean imported,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    OcrJobResponse syncOcrJob(UUID id, UserPrincipal actor);

    ExamFullResponse importExamFromOcrJob(UUID id, ImportOcrExamRequest request, UserPrincipal actor);

    void deleteOcrJob(UUID id, UserPrincipal actor);

    void handleAiWebhook(byte[] rawBody, String signatureHeader, String eventHeader);
}

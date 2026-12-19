package com.edu.exam.ocr.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.ocr.client.dto.AiCatalogOptionResponse;
import com.edu.exam.ocr.client.dto.AiCatalogServiceResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobLogResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import com.edu.exam.ocr.client.dto.AiWebhookPayload;
import com.edu.exam.ocr.dto.CreateOcrJobRequest;
import com.edu.exam.ocr.dto.ImportOcrExamRequest;
import com.edu.exam.ocr.dto.OcrJobResponse;
import com.edu.exam.ocr.dto.OcrJobSummaryResponse;
import com.edu.exam.ocr.entity.OcrJob;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.repository.OcrJobRepository;
import com.edu.exam.ocr.repository.OcrJobSpecification;
import com.edu.exam.ocr.service.OcrExamImporter;
import com.edu.exam.ocr.service.OcrExamImporter.PreparedOcrExamImport;
import com.edu.exam.ocr.service.OcrJobService;
import com.edu.exam.ocr.service.OcrWebhookVerifier;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxService;
import com.edu.exam.security.CustomUserDetailsService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.UserRole;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

/**
 * Triển khai nghiệp vụ OCR: gửi tệp PDF qua Presigned URL sang {@code ai-service},
 * nhận callback Webhook có xác thực HMAC-SHA256, đồng bộ chủ động và import sang Đề thi nháp.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OcrJobServiceImpl implements OcrJobService {

    private final OcrJobRepository ocrJobRepository;
    private final AiServiceClient aiServiceClient;
    private final AiServiceProperties aiServiceProperties;
    private final OcrWebhookVerifier webhookVerifier;
    private final OcrExamImporter ocrExamImporter;
    private final FileStorageService fileStorageService;
    private final CustomUserDetailsService customUserDetailsService;
    private final JsonMapper jsonMapper;
    private final OutboxService outboxService;
    private final TransactionTemplate transactionTemplate;

    private record PreparedSyncDispatch(UUID jobId, AiServiceRunRequest aiRequest) {
    }

    private record ImportSourceSnapshot(
            UUID jobId,
            UUID aiJobId,
            UUID sourceFileId,
            String fallbackTitle,
            Map<String, Object> examJson,
            UUID ownerId
    ) {
    }

    private record SyncCompletionSnapshot(OcrJobResponse response, boolean shouldAutoImport, UUID ownerId) {
    }

    @Override
    public AiCatalogServiceResponse getOcrCatalog() {
        return aiServiceClient.getOcrCatalog()
                .orElseGet(AiCatalogServiceResponse::emptyOcrCatalog);
    }

    @Override
    public List<AiCatalogOptionResponse> listAvailableConfigs() {
        return aiServiceClient.listOcrCatalogOptions();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OcrJobResponse submitOcrJob(CreateOcrJobRequest request, UserPrincipal actor) {
        if (!request.isSync()) {
            return submitAsyncViaOutbox(request, actor);
        }
        return submitSyncOutsideTransaction(request, actor);
    }

    private OcrJobResponse submitAsyncViaOutbox(CreateOcrJobRequest request, UserPrincipal actor) {
        return transactionTemplate.execute(status -> {
            FileResponse sourceFile = validateActivePdfSource(request.sourceFileId(), actor);
            OcrJob job = createQueuedOcrJob(sourceFile, request, actor);

            Map<String, Object> outboxPayload = new LinkedHashMap<>();
            outboxPayload.put("ocrJobId", job.getId().toString());
            outboxPayload.put("sourceFileId", sourceFile.id().toString());
            outboxPayload.put("sourceFilename", sourceFile.originalFilename());
            String cleanConfigCode = trimToNull(request.configCode());
            if (cleanConfigCode != null) {
                outboxPayload.put("configCode", cleanConfigCode);
            }

            outboxService.publish(
                    "OCR_JOB",
                    job.getId(),
                    OutboxEventType.OCR_JOB_DISPATCH,
                    outboxPayload
            );
            return toResponse(job, actor);
        });
    }

    private OcrJobResponse submitSyncOutsideTransaction(CreateOcrJobRequest request, UserPrincipal actor) {
        // TX #1: kiểm tra tệp nguồn, lưu OcrJob và sinh Presigned URL
        PreparedSyncDispatch prepared = transactionTemplate.execute(status -> {
            FileResponse sourceFile = validateActivePdfSource(request.sourceFileId(), actor);
            OcrJob job = createQueuedOcrJob(sourceFile, request, actor);

            String presignedFileUrl = fileStorageService.generateInternalDownloadUrl(
                    sourceFile.id(),
                    Duration.ofSeconds(aiServiceProperties.getPresignedFileTtlSeconds())
            );

            Map<String, Object> aiInput = new LinkedHashMap<>();
            aiInput.put("file_url", presignedFileUrl);
            aiInput.put("filename", sourceFile.originalFilename());

            AiServiceRunRequest aiRequest = new AiServiceRunRequest(
                    job.getId().toString(),
                    trimToNull(request.configCode()),
                    aiInput
            );
            return new PreparedSyncDispatch(job.getId(), aiRequest);
        });

        // Gọi HTTP sang ai-service NGOÀI transaction để không giữ connection DB
        AiServiceJobResponse aiResponse;
        try {
            aiResponse = aiServiceClient.runOcrSync(prepared.aiRequest());
        } catch (RuntimeException ex) {
            transactionTemplate.executeWithoutResult(status ->
                    ocrJobRepository.findByIdAndDeletedAtIsNull(prepared.jobId()).ifPresent(job -> {
                        job.setStatus(OcrJobStatus.FAILED);
                        job.setErrorMessage(ex.getMessage());
                        job.setCompletedAt(Instant.now());
                        ocrJobRepository.save(job);
                    })
            );
            throw ex;
        }

        // TX #2: cập nhật kết quả OCR
        SyncCompletionSnapshot completed = transactionTemplate.execute(status -> {
            OcrJob job = findNonDeletedOrThrow(prepared.jobId());
            applyAiJobResponse(job, aiResponse);
            job = ocrJobRepository.save(job);
            boolean shouldAutoImport = job.isAutoImport()
                    && job.getStatus() == OcrJobStatus.SUCCEEDED
                    && job.getImportedExamId() == null;
            return new SyncCompletionSnapshot(toResponse(job, actor), shouldAutoImport, job.getOwnerId());
        });

        if (completed.shouldAutoImport()) {
            tryAutoImportOutsideTx(prepared.jobId(), actor);
            return transactionTemplate.execute(status -> toResponse(findNonDeletedOrThrow(prepared.jobId()), actor));
        }
        return completed.response();
    }

    private FileResponse validateActivePdfSource(UUID sourceFileId, UserPrincipal actor) {
        FileResponse sourceFile = fileStorageService.getFileMetadata(sourceFileId, actor);
        if (sourceFile.status() != FileStatus.ACTIVE
                || !"application/pdf".equalsIgnoreCase(sourceFile.contentType())) {
            throw new AppException(
                    ErrorCode.OCR_SOURCE_FILE_INVALID,
                    "OCR source file must be an ACTIVE PDF file (current type: " + sourceFile.contentType() + ")"
            );
        }
        return sourceFile;
    }

    private OcrJob createQueuedOcrJob(FileResponse sourceFile, CreateOcrJobRequest request, UserPrincipal actor) {
        OcrJob job = OcrJob.builder()
                .sourceFileId(sourceFile.id())
                .sourceFilename(sourceFile.originalFilename())
                .serviceCode("ocr")
                .configCode(trimToNull(request.configCode()))
                .status(OcrJobStatus.QUEUED)
                .autoImport(request.isAutoImport())
                .ownerId(actor.getId())
                .build();
        return ocrJobRepository.saveAndFlush(job);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OcrJobResponse uploadAndSubmitOcrJob(
            MultipartFile file,
            String configCode,
            boolean sync,
            boolean autoImport,
            UserPrincipal actor
    ) {
        FileResponse uploaded = fileStorageService.uploadFile(
                file,
                FileCategory.EXAM_DOCUMENT,
                FileVisibility.PRIVATE,
                actor
        );
        return submitOcrJob(
                new CreateOcrJobRequest(uploaded.id(), configCode, sync, autoImport),
                actor
        );
    }

    @Override
    public OcrJobResponse getOcrJob(UUID id, UserPrincipal actor) {
        OcrJob job = findNonDeletedOrThrow(id);
        assertCanAccess(job, actor);
        return toResponse(job, actor);
    }

    @Override
    public List<AiServiceJobLogResponse> getOcrJobLogs(UUID id, Integer limit, UserPrincipal actor) {
        OcrJob job = findNonDeletedOrThrow(id);
        assertCanAccess(job, actor);
        if (job.getAiJobId() == null) {
            return List.of();
        }
        return aiServiceClient.listJobLogs(job.getAiJobId(), limit);
    }

    @Override
    public PageResponse<OcrJobSummaryResponse> searchOcrJobs(
            String keyword,
            OcrJobStatus status,
            UUID sourceFileId,
            Boolean imported,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        boolean includeInternalMeta = canManageAll(actor);
        UUID effectiveOwnerId = includeInternalMeta ? ownerId : actor.getId();
        Page<OcrJob> page = ocrJobRepository.findAll(
                OcrJobSpecification.withFilters(keyword, status, sourceFileId, imported, effectiveOwnerId),
                pageable
        );
        return PageResponse.from(page, job -> toSummaryResponse(job, includeInternalMeta));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OcrJobResponse syncOcrJob(UUID id, UserPrincipal actor) {
        UUID aiJobId = transactionTemplate.execute(status -> {
            OcrJob job = findNonDeletedOrThrow(id);
            assertCanAccess(job, actor);
            if (job.getAiJobId() == null) {
                throw new AppException(ErrorCode.OCR_JOB_INVALID_STATE, "OCR job has no remote aiJobId to sync");
            }
            return job.getAiJobId();
        });

        AiServiceJobResponse aiResponse = aiServiceClient.getJob(aiJobId);

        SyncCompletionSnapshot completed = transactionTemplate.execute(status -> {
            OcrJob job = findNonDeletedOrThrow(id);
            applyAiJobResponse(job, aiResponse);
            job = ocrJobRepository.save(job);
            boolean shouldAutoImport = job.isAutoImport()
                    && job.getStatus() == OcrJobStatus.SUCCEEDED
                    && job.getImportedExamId() == null;
            return new SyncCompletionSnapshot(toResponse(job, actor), shouldAutoImport, job.getOwnerId());
        });

        if (completed.shouldAutoImport()) {
            tryAutoImportOutsideTx(id, actor);
            return transactionTemplate.execute(status -> toResponse(findNonDeletedOrThrow(id), actor));
        }
        return completed.response();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ExamFullResponse importExamFromOcrJob(UUID id, ImportOcrExamRequest request, UserPrincipal actor) {
        // TX #1: kiểm tra quyền, trạng thái và trích xuất JSON đề thi
        ImportSourceSnapshot snapshot = transactionTemplate.execute(status -> {
            OcrJob job = findNonDeletedOrThrow(id);
            assertCanAccess(job, actor);

            if (job.getImportedExamId() != null) {
                throw new AppException(
                        ErrorCode.OCR_ALREADY_IMPORTED,
                        "OCR job has already been imported into exam '" + job.getImportedExamId() + "'"
                );
            }
            if (job.getStatus() != OcrJobStatus.SUCCEEDED) {
                throw new AppException(
                        ErrorCode.OCR_JOB_INVALID_STATE,
                        "Only SUCCEEDED OCR jobs can be imported (current status: " + job.getStatus() + ")"
                );
            }

            Map<String, Object> examJson = resolveExamJsonForImport(job, request);
            return new ImportSourceSnapshot(
                    job.getId(),
                    job.getAiJobId(),
                    job.getSourceFileId(),
                    stripPdfExtension(job.getSourceFilename()),
                    examJson,
                    job.getOwnerId()
            );
        });

        // Tải ảnh cắt từ ai-service và upload lên MinIO/S3 NGOÀI transaction DB
        PreparedOcrExamImport prepared = ocrExamImporter.prepareImport(
                snapshot.examJson(),
                snapshot.aiJobId(),
                snapshot.sourceFileId(),
                snapshot.fallbackTitle(),
                request,
                actor
        );

        // TX #2: kiểm tra lại trạng thái, lưu đề thi và cập nhật importedExamId
        try {
            return transactionTemplate.execute(status -> {
                OcrJob job = findNonDeletedOrThrow(id);
                if (job.getImportedExamId() != null) {
                    throw new AppException(
                            ErrorCode.OCR_ALREADY_IMPORTED,
                            "OCR job has already been imported into exam '" + job.getImportedExamId() + "'"
                    );
                }
                if (job.getStatus() != OcrJobStatus.SUCCEEDED) {
                    throw new AppException(
                            ErrorCode.OCR_JOB_INVALID_STATE,
                            "Only SUCCEEDED OCR jobs can be imported (current status: " + job.getStatus() + ")"
                    );
                }

                ExamFullResponse imported = ocrExamImporter.persistPreparedImport(prepared, actor);
                job.setImportedExamId(imported.id());
                job.setImportedAt(Instant.now());
                ocrJobRepository.save(job);
                return imported;
            });
        } catch (RuntimeException ex) {
            ocrExamImporter.compensateUploadedImages(prepared.uploadedImageFileIds(), actor);
            throw ex;
        }
    }

    @Override
    @Transactional
    public void deleteOcrJob(UUID id, UserPrincipal actor) {
        OcrJob job = findNonDeletedOrThrow(id);
        assertCanAccess(job, actor);

        job.setDeletedAt(Instant.now());
        ocrJobRepository.save(job);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void handleAiWebhook(byte[] rawBody, String signatureHeader, String eventHeader) {
        webhookVerifier.verifyOrThrow(rawBody, signatureHeader);

        AiWebhookPayload payload;
        try {
            payload = jsonMapper.readValue(rawBody, AiWebhookPayload.class);
        } catch (RuntimeException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Malformed AI webhook JSON payload", ex);
        }

        ImportSourceSnapshot autoImportSnapshot = transactionTemplate.execute(status -> {
            Optional<OcrJob> maybeJob = resolveOcrJobFromWebhook(payload);
            if (maybeJob.isEmpty()) {
                log.info("Ignoring AI webhook for unknown external_id='{}', job_id='{}'",
                        payload.externalId(), payload.jobId());
                return null;
            }

            OcrJob job = maybeJob.get();
            OcrJobStatus nextStatus = resolveStatusFromWebhook(payload, eventHeader);
            boolean alreadyTerminal = job.getStatus() == OcrJobStatus.SUCCEEDED || job.getStatus() == OcrJobStatus.FAILED;
            boolean needsAutoImport = job.isAutoImport()
                    && nextStatus == OcrJobStatus.SUCCEEDED
                    && job.getImportedExamId() == null;
            if (alreadyTerminal && job.getStatus() == nextStatus && !needsAutoImport) {
                log.debug("Ignoring duplicate terminal AI webhook event='{}' for ocrJobId={} (status={})",
                        payload.event(), job.getId(), job.getStatus());
                return null;
            }

            if (payload.jobId() != null && job.getAiJobId() == null) {
                job.setAiJobId(payload.jobId());
            }
            if (payload.pipelineType() != null) {
                job.setPipelineType(payload.pipelineType());
            }
            if (payload.model() != null) {
                job.setModel(payload.model());
            }

            job.setStatus(nextStatus);
            job.setErrorMessage(payload.error());

            if (payload.output() != null) {
                job.setRawOutput(payload.output());
                job.setSchemaErrors(extractSchemaErrors(payload.output()));
            }

            if (payload.usage() != null) {
                AiWebhookPayload.AiWebhookUsage usage = payload.usage();
                if (usage.inputTokens() != null) {
                    job.setInputTokens(usage.inputTokens());
                }
                if (usage.outputTokens() != null) {
                    job.setOutputTokens(usage.outputTokens());
                }
                if (usage.cachedTokens() != null) {
                    job.setCachedTokens(usage.cachedTokens());
                }
                if (usage.credits() != null) {
                    job.setCredits(usage.credits());
                }
                if (usage.costUsd() != null) {
                    job.setCostUsd(usage.costUsd());
                }
                if (usage.usageMeta() != null) {
                    job.setUsageMeta(usage.usageMeta());
                }
                if (usage.durationMs() != null) {
                    job.setDurationMs(usage.durationMs());
                }
            }

            if (nextStatus == OcrJobStatus.SUCCEEDED || nextStatus == OcrJobStatus.FAILED) {
                job.setCompletedAt(payload.finishedAt() != null ? payload.finishedAt() : Instant.now());
            }

            job = ocrJobRepository.save(job);
            log.info("Processed AI webhook event='{}' for ocrJobId={} (aiJobId={}, status={})",
                    payload.event(), job.getId(), job.getAiJobId(), job.getStatus());

            if (job.isAutoImport() && job.getStatus() == OcrJobStatus.SUCCEEDED && job.getImportedExamId() == null) {
                try {
                    Map<String, Object> examJson = resolveExamJsonForImport(job, null);
                    return new ImportSourceSnapshot(
                            job.getId(),
                            job.getAiJobId(),
                            job.getSourceFileId(),
                            stripPdfExtension(job.getSourceFilename()),
                            examJson,
                            job.getOwnerId()
                    );
                } catch (RuntimeException ex) {
                    log.warn("Auto-import skipped after webhook for ocrJobId={}: {}", job.getId(), ex.getMessage());
                }
            }
            return null;
        });

        if (autoImportSnapshot != null) {
            try {
                UserPrincipal owner = customUserDetailsService.loadUserById(autoImportSnapshot.ownerId());
                runPreparedAutoImport(autoImportSnapshot, owner);
            } catch (RuntimeException ex) {
                log.warn("Auto-import failed after webhook for ocrJobId={}: {}",
                        autoImportSnapshot.jobId(), ex.getMessage());
            }
        }
    }

    private void tryAutoImportOutsideTx(UUID jobId, UserPrincipal owner) {
        try {
            ImportSourceSnapshot snapshot = transactionTemplate.execute(status -> {
                OcrJob job = ocrJobRepository.findByIdAndDeletedAtIsNull(jobId).orElse(null);
                if (job == null || job.getStatus() != OcrJobStatus.SUCCEEDED || job.getImportedExamId() != null) {
                    return null;
                }
                Map<String, Object> examJson = resolveExamJsonForImport(job, null);
                return new ImportSourceSnapshot(
                        job.getId(),
                        job.getAiJobId(),
                        job.getSourceFileId(),
                        stripPdfExtension(job.getSourceFilename()),
                        examJson,
                        job.getOwnerId()
                );
            });
            if (snapshot != null) {
                runPreparedAutoImport(snapshot, owner);
            }
        } catch (RuntimeException ex) {
            log.warn("Auto-import skipped/failed for ocrJobId={}: {}", jobId, ex.getMessage());
        }
    }

    private void runPreparedAutoImport(ImportSourceSnapshot snapshot, UserPrincipal owner) {
        PreparedOcrExamImport prepared = ocrExamImporter.prepareImport(
                snapshot.examJson(),
                snapshot.aiJobId(),
                snapshot.sourceFileId(),
                snapshot.fallbackTitle(),
                null,
                owner
        );
        try {
            ExamFullResponse imported = transactionTemplate.execute(status -> {
                OcrJob job = findNonDeletedOrThrow(snapshot.jobId());
                if (job.getImportedExamId() != null || job.getStatus() != OcrJobStatus.SUCCEEDED) {
                    return null;
                }
                ExamFullResponse created = ocrExamImporter.persistPreparedImport(prepared, owner);
                job.setImportedExamId(created.id());
                job.setImportedAt(Instant.now());
                ocrJobRepository.save(job);
                return created;
            });
            if (imported != null) {
                log.info("Auto-imported ocrJobId={} into draft examId={} (numericId={})",
                        snapshot.jobId(), imported.id(), imported.numericId());
            } else {
                ocrExamImporter.compensateUploadedImages(prepared.uploadedImageFileIds(), owner);
            }
        } catch (RuntimeException ex) {
            ocrExamImporter.compensateUploadedImages(prepared.uploadedImageFileIds(), owner);
            throw ex;
        }
    }

    private void applyAiJobResponse(OcrJob job, AiServiceJobResponse response) {
        if (response.id() != null) {
            job.setAiJobId(response.id());
        }
        if (response.pipelineType() != null) {
            job.setPipelineType(response.pipelineType());
        }
        if (response.model() != null) {
            job.setModel(response.model());
        }
        OcrJobStatus mappedStatus = OcrJobStatus.fromAiStatus(response.status());
        job.setStatus(mappedStatus);
        job.setErrorMessage(response.error());

        if (response.output() != null) {
            job.setRawOutput(response.output());
            job.setSchemaErrors(extractSchemaErrors(response.output()));
        }
        if (response.inputTokens() != null) {
            job.setInputTokens(response.inputTokens());
        }
        if (response.outputTokens() != null) {
            job.setOutputTokens(response.outputTokens());
        }
        if (response.cachedTokens() != null) {
            job.setCachedTokens(response.cachedTokens());
        }
        if (response.credits() != null) {
            job.setCredits(response.credits());
        }
        if (response.costUsd() != null) {
            job.setCostUsd(response.costUsd());
        }
        if (response.usageMeta() != null) {
            job.setUsageMeta(response.usageMeta());
        }
        if (response.durationMs() != null) {
            job.setDurationMs(response.durationMs());
        }
        if (mappedStatus == OcrJobStatus.SUCCEEDED || mappedStatus == OcrJobStatus.FAILED) {
            job.setCompletedAt(response.finishedAt() != null ? response.finishedAt() : Instant.now());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveExamJsonForImport(OcrJob job, ImportOcrExamRequest request) {
        if (request != null && request.examOverride() != null && !request.examOverride().isEmpty()) {
            return request.examOverride();
        }
        Map<String, Object> rawOutput = job.getRawOutput();
        if (rawOutput == null || rawOutput.isEmpty()) {
            throw new AppException(ErrorCode.OCR_IMPORT_INVALID, "OCR job has no output payload to import");
        }
        Object nestedExam = rawOutput.get("exam");
        if (nestedExam instanceof Map<?, ?> examMap && !examMap.isEmpty()) {
            return (Map<String, Object>) examMap;
        }
        if (rawOutput.containsKey("sections") && rawOutput.containsKey("meta")) {
            return rawOutput;
        }
        throw new AppException(ErrorCode.OCR_IMPORT_INVALID, "OCR output does not contain an 'exam' payload");
    }

    private Optional<OcrJob> resolveOcrJobFromWebhook(AiWebhookPayload payload) {
        if (payload.externalId() != null && !payload.externalId().isBlank()) {
            try {
                UUID localId = UUID.fromString(payload.externalId().trim());
                Optional<OcrJob> byExternal = ocrJobRepository.findByIdAndDeletedAtIsNull(localId);
                if (byExternal.isPresent()) {
                    return byExternal;
                }
            } catch (IllegalArgumentException ignored) {
                // external_id không phải UUID nội bộ -> thử tra theo aiJobId
            }
        }
        if (payload.jobId() != null) {
            return ocrJobRepository.findByAiJobIdAndDeletedAtIsNull(payload.jobId());
        }
        return Optional.empty();
    }

    private OcrJobStatus resolveStatusFromWebhook(AiWebhookPayload payload, String eventHeader) {
        if (payload.status() != null && !payload.status().isBlank()) {
            return OcrJobStatus.fromAiStatus(payload.status());
        }
        String event = payload.event() != null ? payload.event() : eventHeader;
        if ("job.completed".equalsIgnoreCase(event)) {
            return OcrJobStatus.SUCCEEDED;
        }
        if ("job.failed".equalsIgnoreCase(event)) {
            return OcrJobStatus.FAILED;
        }
        return OcrJobStatus.RUNNING;
    }

    private List<String> extractSchemaErrors(Map<String, Object> rawOutput) {
        if (rawOutput == null) {
            return List.of();
        }
        Object rawErrors = rawOutput.get("schema_errors");
        if (!(rawErrors instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item != null) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    private OcrJob findNonDeletedOrThrow(UUID id) {
        return ocrJobRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.OCR_JOB_NOT_FOUND));
    }

    private void assertCanAccess(OcrJob job, UserPrincipal actor) {
        if (canManageAll(actor) || job.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to access this OCR job");
    }

    private boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private OcrJobResponse toResponse(OcrJob job, UserPrincipal actor) {
        boolean includeInternalMeta = canManageAll(actor);
        return new OcrJobResponse(
                job.getId(),
                job.getAiJobId(),
                job.getSourceFileId(),
                job.getSourceFilename(),
                job.getServiceCode(),
                job.getConfigCode(),
                includeInternalMeta ? job.getPipelineType() : null,
                includeInternalMeta ? job.getModel() : null,
                job.getStatus(),
                job.isAutoImport(),
                job.getRawOutput(),
                job.getSchemaErrors() != null ? job.getSchemaErrors() : List.of(),
                job.getUsageMeta(),
                job.getInputTokens(),
                job.getOutputTokens(),
                job.getCachedTokens(),
                job.getCredits() != null ? job.getCredits() : BigDecimal.ZERO,
                job.getCostUsd() != null ? job.getCostUsd() : BigDecimal.ZERO,
                job.getDurationMs(),
                job.getErrorMessage(),
                job.getImportedExamId(),
                job.getImportedAt(),
                job.getOwnerId(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getCompletedAt()
        );
    }

    private OcrJobSummaryResponse toSummaryResponse(OcrJob job, boolean includeInternalMeta) {
        return new OcrJobSummaryResponse(
                job.getId(),
                job.getAiJobId(),
                job.getSourceFileId(),
                job.getSourceFilename(),
                job.getConfigCode(),
                includeInternalMeta ? job.getPipelineType() : null,
                includeInternalMeta ? job.getModel() : null,
                job.getStatus(),
                job.isAutoImport(),
                job.getSchemaErrors() != null ? job.getSchemaErrors().size() : 0,
                job.getInputTokens(),
                job.getOutputTokens(),
                job.getCostUsd() != null ? job.getCostUsd() : BigDecimal.ZERO,
                job.getDurationMs(),
                job.getErrorMessage(),
                job.getImportedExamId(),
                job.getImportedAt(),
                job.getOwnerId(),
                job.getCreatedAt(),
                job.getCompletedAt()
        );
    }

    private String stripPdfExtension(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        String trimmed = filename.trim();
        if (trimmed.toLowerCase().endsWith(".pdf")) {
            return trimmed.substring(0, trimmed.length() - 4);
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

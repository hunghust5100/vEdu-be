package com.edu.exam.ocr.client;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.dto.AiCatalogOptionResponse;
import com.edu.exam.ocr.client.dto.AiCatalogServiceResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobLogResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * HTTP Client giao tiếp với {@code ai-service} theo hợp đồng Client API Key
 * (đọc Client Service Catalog, gửi job OCR async/sync, đồng bộ job, đọc logs và tải ảnh cắt).
 */
@Slf4j
@Component
public class AiServiceClient {

    private static final ParameterizedTypeReference<List<AiServiceJobLogResponse>> JOB_LOG_LIST_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<AiJobPageResponse> JOB_PAGE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record AiJobPageResponse(List<AiServiceJobResponse> items) {
    }

    private final RestClient restClient;

    public AiServiceClient(@Qualifier("aiServiceRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<AiCatalogServiceResponse> getOcrCatalog() {
        try {
            AiCatalogServiceResponse result = restClient.get()
                    .uri("/api/v1/catalog/services/ocr")
                    .retrieve()
                    .body(AiCatalogServiceResponse.class);
            return Optional.ofNullable(result);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                log.info("AI service OCR catalog returned 404 (no public OCR options configured yet)");
                return Optional.empty();
            }
            throw mapResponseException("Failed to fetch OCR catalog from AI service", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service to fetch OCR catalog", ex);
        }
    }

    public List<AiCatalogOptionResponse> listOcrCatalogOptions() {
        return getOcrCatalog()
                .map(AiCatalogServiceResponse::options)
                .filter(opts -> opts != null && !opts.isEmpty())
                .orElse(List.of());
    }

    public AiServiceJobResponse enqueueOcrJob(AiServiceRunRequest request) {
        try {
            AiServiceJobResponse response = restClient.post()
                    .uri("/api/v1/services/ocr/jobs")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(AiServiceJobResponse.class);
            if (response == null || response.id() == null) {
                throw new AppException(ErrorCode.AI_SERVICE_ERROR, "AI service returned empty job response");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw mapResponseException("AI service rejected OCR job submission", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service to enqueue OCR job", ex);
        }
    }

    public AiServiceJobResponse runOcrSync(AiServiceRunRequest request) {
        try {
            AiServiceJobResponse response = restClient.post()
                    .uri("/api/v1/services/ocr/run")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(AiServiceJobResponse.class);
            if (response == null || response.id() == null) {
                throw new AppException(ErrorCode.AI_SERVICE_ERROR, "AI service returned empty sync OCR response");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw mapResponseException("AI service failed during synchronous OCR run", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service for synchronous OCR run", ex);
        }
    }

    public AiServiceJobResponse getJob(UUID aiJobId) {
        try {
            AiServiceJobResponse response = restClient.get()
                    .uri("/api/v1/jobs/{jobId}", aiJobId)
                    .retrieve()
                    .body(AiServiceJobResponse.class);
            if (response == null) {
                throw new AppException(ErrorCode.AI_SERVICE_ERROR, "AI service returned empty job detail");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw mapResponseException("Failed to fetch job '" + aiJobId + "' from AI service", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service to sync job '" + aiJobId + "'", ex);
        }
    }

    public List<AiServiceJobLogResponse> listJobLogs(UUID aiJobId, Integer limit) {
        try {
            List<AiServiceJobLogResponse> logs = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder.path("/api/v1/jobs/{jobId}/logs");
                        if (limit != null && limit > 0) {
                            builder.queryParam("limit", Math.min(limit, 500));
                        }
                        return builder.build(aiJobId);
                    })
                    .retrieve()
                    .body(JOB_LOG_LIST_TYPE);
            return logs != null ? logs : List.of();
        } catch (RestClientResponseException ex) {
            throw mapResponseException("Failed to fetch logs for job '" + aiJobId + "' from AI service", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service to fetch logs for job '" + aiJobId + "'", ex);
        }
    }

    /**
     * Tra cứu job theo {@code external_id} trên {@code ai-service} để đảm bảo idempotency khi Outbox retry
     * (tránh gửi trùng gây tốn token LLM nếu lần trước timeout sau khi AI Service đã nhận job).
     */
    public Optional<AiServiceJobResponse> findJobByExternalId(String serviceCode, String externalId) {
        try {
            AiJobPageResponse page = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/v1/jobs")
                            .queryParam("service_code", serviceCode)
                            .queryParam("external_id", externalId)
                            .queryParam("limit", 1)
                            .build())
                    .retrieve()
                    .body(JOB_PAGE_TYPE);
            if (page == null || page.items() == null || page.items().isEmpty()) {
                return Optional.empty();
            }
            return Optional.ofNullable(page.items().getFirst());
        } catch (RestClientResponseException ex) {
            throw mapResponseException("Failed to lookup job by external_id '" + externalId + "'", ex);
        } catch (RestClientException ex) {
            throw mapConnectivityException("Unable to reach AI service to lookup external_id '" + externalId + "'", ex);
        }
    }

    /**
     * Tải ảnh hình vẽ đã cắt từ {@code GET /api/v1/jobs/{jobId}/images/{filename}} của {@code ai-service}.
     * Trả về {@link Optional#empty()} nếu không tìm thấy ảnh (không làm đổ toàn bộ quá trình import).
     */
    public Optional<byte[]> downloadJobImage(UUID aiJobId, String filename) {
        if (aiJobId == null || filename == null || filename.isBlank()) {
            return Optional.empty();
        }
        try {
            byte[] bytes = restClient.get()
                    .uri("/api/v1/jobs/{jobId}/images/{filename}", aiJobId, filename)
                    .retrieve()
                    .body(byte[].class);
            return bytes != null && bytes.length > 0 ? Optional.of(bytes) : Optional.empty();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                log.warn("Cropped OCR image '{}' not found on AI service for job {}", filename, aiJobId);
                return Optional.empty();
            }
            log.warn("Failed to download OCR image '{}' for job {} (HTTP {}): {}",
                    filename, aiJobId, ex.getStatusCode().value(), ex.getMessage());
            return Optional.empty();
        } catch (RestClientException ex) {
            log.warn("Failed to download OCR image '{}' for job {}: {}", filename, aiJobId, ex.getMessage());
            return Optional.empty();
        }
    }

    private AppException mapResponseException(String prefix, RestClientResponseException ex) {
        int statusCode = ex.getStatusCode().value();
        String body = ex.getResponseBodyAsString();
        String snippet = body.length() > 300 ? body.substring(0, 300) : body;
        String message = prefix + " (HTTP " + statusCode + ")" + (snippet.isBlank() ? "" : ": " + snippet);
        log.error("{}", message);

        return switch (statusCode) {
            case 400, 422 -> new AiServiceNonRetryableException(ErrorCode.INVALID_REQUEST, message, ex);
            case 403 -> new AiServiceNonRetryableException(ErrorCode.FORBIDDEN, message, ex);
            case 404 -> new AiServiceNonRetryableException(ErrorCode.RESOURCE_NOT_FOUND, message, ex);
            case 401 -> new AiServiceNonRetryableException(ErrorCode.AI_SERVICE_ERROR, message, ex);
            default -> new AppException(ErrorCode.AI_SERVICE_ERROR, message, ex);
        };
    }

    private AppException mapConnectivityException(String message, RestClientException ex) {
        log.error("{}: {}", message, ex.getMessage(), ex);
        return new AppException(ErrorCode.AI_SERVICE_UNAVAILABLE, message, ex);
    }
}

package com.edu.exam.ocr.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.dto.AiCatalogServiceResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobLogResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class AiServiceClientTest {

    private HttpServer server;
    private AiServiceClient client;
    private volatile int responseStatus = 200;
    private volatile String responseBody = "{}";

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        int port = server.getAddress().getPort();
        RestClient restClient = RestClient.builder()
                .baseUrl("http://127.0.0.1:" + port)
                .defaultHeader("X-API-Key", "client-test-key")
                .build();
        client = new AiServiceClient(restClient);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void getOcrCatalog_parsesCleanCatalogAndReturnsEmptyOn404() {
        responseStatus = 200;
        responseBody = """
                {
                  "service_code": "ocr",
                  "name": "Trích xuất đề thi (OCR)",
                  "description": "Chuyển đổi PDF",
                  "supports_sync": true,
                  "supports_async": true,
                  "input_modes": ["file_url"],
                  "default_option_code": "standard",
                  "options": [
                    {"code": "standard", "name": "Tiêu chuẩn", "tier": "standard", "is_default": true, "display_order": 0}
                  ]
                }
                """;

        Optional<AiCatalogServiceResponse> catalog = client.getOcrCatalog();
        assertThat(catalog).isPresent();
        assertThat(catalog.get().defaultOptionCode()).isEqualTo("standard");
        assertThat(catalog.get().options()).hasSize(1);
        assertThat(catalog.get().options().getFirst().code()).isEqualTo("standard");

        responseStatus = 404;
        responseBody = "{\"detail\":\"Not found\"}";
        assertThat(client.getOcrCatalog()).isEmpty();
        assertThat(client.listOcrCatalogOptions()).isEmpty();
    }

    @Test
    void enqueueOcrJob_maps4xxToNonRetryableAnd5xxToRetryable() {
        AiServiceRunRequest req = new AiServiceRunRequest(
                UUID.randomUUID().toString(),
                "internal_only",
                Map.of("file_url", "http://host.docker.internal:9000/exam-files/a.pdf")
        );

        responseStatus = 403;
        responseBody = "{\"detail\":\"Internal config only\"}";
        assertThatThrownBy(() -> client.enqueueOcrJob(req))
                .isInstanceOf(AiServiceNonRetryableException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        responseStatus = 422;
        responseBody = "{\"detail\":\"Validation failed\"}";
        assertThatThrownBy(() -> client.enqueueOcrJob(req))
                .isInstanceOf(AiServiceNonRetryableException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        responseStatus = 502;
        responseBody = "{\"detail\":\"Upstream error\"}";
        assertThatThrownBy(() -> client.enqueueOcrJob(req))
                .isInstanceOf(AppException.class)
                .isNotInstanceOf(AiServiceNonRetryableException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AI_SERVICE_ERROR);
    }

    @Test
    void listJobLogs_parsesLogsArray() {
        UUID jobId = UUID.randomUUID();
        responseStatus = 200;
        responseBody = """
                [
                  {
                    "id": 1,
                    "job_id": "%s",
                    "step": "render_pages",
                    "status": "succeeded",
                    "attempt": 1,
                    "duration_ms": 250,
                    "tokens_in": 100,
                    "tokens_out": 50,
                    "credits": 0,
                    "cost_usd": 0.001,
                    "detail": {"pages": 4},
                    "created_at": "2026-12-20T00:00:00Z"
                  }
                ]
                """.formatted(jobId);

        List<AiServiceJobLogResponse> logs = client.listJobLogs(jobId, 20);
        assertThat(logs).hasSize(1);
        assertThat(logs.getFirst().step()).isEqualTo("render_pages");
        assertThat(logs.getFirst().tokensIn()).isEqualTo(100);
    }
}

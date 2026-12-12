package com.edu.exam.outbox.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.outbox.dto.OutboxEventResponse;
import com.edu.exam.outbox.dto.OutboxStatsResponse;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxRelayService;
import com.edu.exam.outbox.service.OutboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản trị Transactional Outbox (chỉ dành cho {@code ADMIN}): theo dõi, thống kê,
 * kích hoạt relay ngay và retry các sự kiện {@code DEAD}.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/admin/outbox")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Outbox Admin", description = "Quản trị và giám sát Transactional Outbox (chỉ ADMIN)")
public class OutboxAdminController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "nextRetryAt",
            "processedAt",
            "status",
            "eventType",
            "retryCount"
    );

    private final OutboxService outboxService;
    private final OutboxRelayService outboxRelayService;

    @GetMapping
    @Operation(summary = "Tra cứu danh sách sự kiện Outbox có phân trang và bộ lọc")
    public ResponseEntity<ApiResponse<PageResponse<OutboxEventResponse>>> searchEvents(
            @RequestParam(required = false) OutboxEventStatus status,
            @RequestParam(required = false) OutboxEventType eventType,
            @RequestParam(required = false) String aggregateType,
            @RequestParam(required = false) UUID aggregateId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(ApiResponse.ok(
                outboxService.searchEvents(status, eventType, aggregateType, aggregateId, pageable)
        ));
    }

    @GetMapping("/stats")
    @Operation(summary = "Thống kê số lượng sự kiện Outbox theo trạng thái (PENDING/PROCESSING/PROCESSED/DEAD)")
    public ResponseEntity<ApiResponse<OutboxStatsResponse>> getStats() {
        return ResponseEntity.ok(ApiResponse.ok(outboxService.getStats()));
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "Đưa một sự kiện DEAD quay lại PENDING để hệ thống gửi lại")
    public ResponseEntity<ApiResponse<OutboxEventResponse>> retryEvent(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                outboxService.retryDeadEvent(id),
                "Outbox event queued for retry"
        ));
    }

    @PostMapping("/relay-now")
    @Operation(summary = "Kích hoạt relay xử lý ngay một lô sự kiện Outbox đến hạn")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> relayNow() {
        int processed = outboxRelayService.relayDueEvents();
        return ResponseEntity.ok(ApiResponse.ok(
                Map.of("processedCount", processed),
                "Outbox relay executed"
        ));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Unsupported sortBy field: '" + sortBy + "'"
            );
        }

        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Unsupported sortDir value: '" + sortDir + "'"
            );
        }

        return PageRequest.of(safePage, safeSize, Sort.by(direction, sortBy));
    }
}

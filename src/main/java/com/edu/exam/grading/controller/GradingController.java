package com.edu.exam.grading.controller;

import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.grading.dto.GradeAnswerRequest;
import com.edu.exam.grading.dto.GradingAdjustmentResponse;
import com.edu.exam.grading.dto.GradingAttemptDetailResponse;
import com.edu.exam.grading.dto.GradingQueueItemResponse;
import com.edu.exam.grading.dto.QuestionGradingEntryResponse;
import com.edu.exam.grading.service.GradingService;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller hàng đợi chấm tự luận, chấm theo rubric, chấm ẩn danh theo từng câu hỏi,
 * phúc khảo (append-only {@code GradingAdjustment}), chấm lại và công bố điểm hàng loạt.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/grading")
@RequiredArgsConstructor
@Tag(name = "Grading", description = "Hàng đợi chấm tự luận, chấm rubric, phúc khảo và công bố điểm")
public class GradingController {

    private final GradingService gradingService;

    @GetMapping("/queue")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Hàng đợi bài nộp cần chấm (mặc định PENDING_MANUAL_GRADING)")
    public ResponseEntity<ApiResponse<PageResponse<GradingQueueItemResponse>>> listGradingQueue(
            @RequestParam(required = false) UUID examSessionId,
            @RequestParam(required = false) UUID classroomId,
            @RequestParam(required = false) AttemptStatus status,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, AppConstants.MAX_SIZE),
                Sort.by(Sort.Direction.ASC, "submittedAt")
        );
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.listGradingQueue(examSessionId, classroomId, status, pageable, principal)
        ));
    }

    @GetMapping("/attempts/{attemptId}")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Chi tiết bài làm phục vụ chấm điểm (kèm đáp án, lời giải, rubric)")
    public ResponseEntity<ApiResponse<GradingAttemptDetailResponse>> getAttemptForGrading(
            @PathVariable UUID attemptId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.getAttemptForGrading(attemptId, principal)
        ));
    }

    @GetMapping("/sessions/{sessionId}/questions/{questionId}")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Danh sách bài làm của một câu hỏi trong kỳ thi (hỗ trợ chấm ẩn danh)")
    public ResponseEntity<ApiResponse<List<QuestionGradingEntryResponse>>> listQuestionResponsesForGrading(
            @PathVariable UUID sessionId,
            @PathVariable UUID questionId,
            @RequestParam(defaultValue = "false") boolean anonymous,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.listQuestionResponsesForGrading(sessionId, questionId, anonymous, principal)
        ));
    }

    @PutMapping("/attempts/{attemptId}/answers/{answerId}")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Chấm điểm 1 câu hỏi (rubric + nhận xét) và ghi nhật ký GradingAdjustment")
    public ResponseEntity<ApiResponse<GradingAttemptDetailResponse>> gradeAnswer(
            @PathVariable UUID attemptId,
            @PathVariable UUID answerId,
            @Valid @RequestBody GradeAnswerRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.gradeAnswer(attemptId, answerId, request, principal),
                "Answer graded successfully"
        ));
    }

    @PostMapping("/attempts/{attemptId}/regrade")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Chấm lại tự động một bài làm (tùy chọn ghi đè điểm chấm tay)")
    public ResponseEntity<ApiResponse<GradingAttemptDetailResponse>> regradeAttempt(
            @PathVariable UUID attemptId,
            @RequestParam(defaultValue = "false") boolean overrideManual,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.regradeAttempt(attemptId, overrideManual, principal),
                "Attempt regraded successfully"
        ));
    }

    @PostMapping("/sessions/{sessionId}/publish")
    @PreAuthorize("hasAuthority('GRADING_PUBLISH')")
    @Operation(summary = "Công bố điểm hàng loạt cho toàn bộ bài đã chấm xong của kỳ thi")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> publishSessionGrades(
            @PathVariable UUID sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.publishSessionGrades(sessionId, principal),
                "Session grades published successfully"
        ));
    }

    @GetMapping("/attempts/{attemptId}/adjustments")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Lịch sử chấm điểm và phúc khảo (append-only) của bài làm")
    public ResponseEntity<ApiResponse<List<GradingAdjustmentResponse>>> listAdjustments(
            @PathVariable UUID attemptId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                gradingService.listAdjustments(attemptId, principal)
        ));
    }
}

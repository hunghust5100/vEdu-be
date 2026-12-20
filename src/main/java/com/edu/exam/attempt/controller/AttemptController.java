package com.edu.exam.attempt.controller;

import com.edu.exam.attempt.dto.AttemptPaperResponse;
import com.edu.exam.attempt.dto.AttemptResultResponse;
import com.edu.exam.attempt.dto.AttemptSummaryResponse;
import com.edu.exam.attempt.dto.CheckPracticeAnswerRequest;
import com.edu.exam.attempt.dto.CheckPracticeAnswerResponse;
import com.edu.exam.attempt.dto.LogAttemptEventRequest;
import com.edu.exam.attempt.dto.SaveAttemptAnswersRequest;
import com.edu.exam.attempt.dto.StartPracticeAttemptRequest;
import com.edu.exam.attempt.dto.StartSessionAttemptRequest;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.service.AttemptService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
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
 * REST Controller động cơ làm bài thi chính thức ({@code EXAM_SESSION}) và luyện tập ({@code PRACTICE}).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX)
@RequiredArgsConstructor
@Tag(name = "Attempts", description = "Làm bài thi chính thức, luyện tập đề thi, autosave và nộp bài idempotent")
public class AttemptController {

    private final AttemptService attemptService;

    @PostMapping("/exam-sessions/{sessionId}/attempts")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Bắt đầu hoặc resume lượt thi chính thức trong kỳ thi")
    public ResponseEntity<ApiResponse<AttemptPaperResponse>> startSessionAttempt(
            @PathVariable UUID sessionId,
            @Valid @RequestBody(required = false) StartSessionAttemptRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                attemptService.startSessionAttempt(sessionId, request, principal),
                "Exam session attempt ready"
        ));
    }

    @PostMapping("/practice/exams/{examId}/attempts")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Bắt đầu lượt luyện tập từ đề thi (hỗ trợ lọc section & làm lại câu sai)")
    public ResponseEntity<ApiResponse<AttemptPaperResponse>> startPracticeAttempt(
            @PathVariable UUID examId,
            @Valid @RequestBody(required = false) StartPracticeAttemptRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                attemptService.startPracticeAttempt(examId, request, principal),
                "Practice attempt started"
        ));
    }

    @GetMapping("/attempts/my")
    @PreAuthorize("hasAuthority('ATTEMPT_READ_OWN')")
    @Operation(summary = "Lịch sử làm bài và luyện tập của tôi")
    public ResponseEntity<ApiResponse<PageResponse<AttemptSummaryResponse>>> listMyAttempts(
            @RequestParam(required = false) AttemptMode mode,
            @RequestParam(required = false) UUID examId,
            @RequestParam(required = false) UUID examSessionId,
            @RequestParam(required = false) AttemptStatus status,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, AppConstants.MAX_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        return ResponseEntity.ok(ApiResponse.ok(
                attemptService.listMyAttempts(mode, examId, examSessionId, status, pageable, principal)
        ));
    }

    @GetMapping("/attempts/{id}")
    @PreAuthorize("hasAuthority('ATTEMPT_READ_OWN')")
    @Operation(summary = "Lấy đề bài và các câu đã lưu để resume (không lộ đáp án/rubric)")
    public ResponseEntity<ApiResponse<AttemptPaperResponse>> getAttemptPaper(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(attemptService.getAttemptPaper(id, principal)));
    }

    @PutMapping("/attempts/{id}/answers")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Autosave 1 câu hoặc danh sách nhiều câu (batch)")
    public ResponseEntity<ApiResponse<AttemptPaperResponse>> saveAnswers(
            @PathVariable UUID id,
            @Valid @RequestBody SaveAttemptAnswersRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                attemptService.saveAnswers(id, request, principal),
                "Answers saved successfully"
        ));
    }

    @PostMapping("/attempts/{id}/answers/{questionId}/check")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Kiểm tra tức thì 1 câu (chỉ hợp lệ với PRACTICE có instantFeedback)")
    public ResponseEntity<ApiResponse<CheckPracticeAnswerResponse>> checkPracticeAnswer(
            @PathVariable UUID id,
            @PathVariable UUID questionId,
            @Valid @RequestBody(required = false) CheckPracticeAnswerRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                attemptService.checkPracticeAnswer(id, questionId, request, principal)
        ));
    }

    @PostMapping("/attempts/{id}/events")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Ghi nhận sự kiện chống gian lận nhẹ (TAB_SWITCH, BLUR, RECONNECT)")
    public ResponseEntity<ApiResponse<Void>> logEvent(
            @PathVariable UUID id,
            @Valid @RequestBody LogAttemptEventRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        attemptService.logEvent(id, request, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Event logged"));
    }

    @PostMapping("/attempts/{id}/submit")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Nộp bài (idempotent) và tự động chấm 6/7 loại câu hỏi")
    public ResponseEntity<ApiResponse<AttemptResultResponse>> submitAttempt(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                attemptService.submitAttempt(id, principal),
                "Attempt submitted successfully"
        ));
    }

    @GetMapping("/attempts/{id}/result")
    @PreAuthorize("hasAuthority('ATTEMPT_READ_OWN')")
    @Operation(summary = "Xem kết quả bài làm (lọc theo ResultVisibilityPolicy với học sinh)")
    public ResponseEntity<ApiResponse<AttemptResultResponse>> getAttemptResult(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(attemptService.getAttemptResult(id, principal)));
    }
}

package com.edu.exam.topic.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.CreateTopicRequest;
import com.edu.exam.topic.dto.TopicResponse;
import com.edu.exam.topic.dto.TopicTreeNodeResponse;
import com.edu.exam.topic.dto.UpdateTopicRequest;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.TopicStatus;
import com.edu.exam.topic.service.TopicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản trị và tra cứu danh mục Topic phân tầng (Cấp học + Môn học + Chuyên đề / Dạng bài).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/topics")
@RequiredArgsConstructor
@Tag(name = "Topics", description = "Danh mục Topic phân tầng gộp (Cấp học / Môn / Chuyên đề / Dạng bài)")
public class TopicController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "code",
            "name",
            "subject",
            "educationLevel",
            "fullPath",
            "sortOrder",
            "createdAt",
            "updatedAt"
    );

    private final TopicService topicService;

    @PostMapping
    @PreAuthorize("hasAuthority('TOPIC_MANAGE')")
    @Operation(summary = "Tạo mới Topic phân tầng (chỉ ADMIN)")
    public ResponseEntity<ApiResponse<TopicResponse>> createTopic(
            @Valid @RequestBody CreateTopicRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        TopicResponse response = topicService.createTopic(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Topic created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TOPIC_READ')")
    @Operation(summary = "Tìm kiếm và phân trang danh mục Topic")
    public ResponseEntity<ApiResponse<PageResponse<TopicResponse>>> searchTopics(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) UUID parentId,
            @RequestParam(required = false) Boolean rootOnly,
            @RequestParam(required = false) TopicStatus status,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "fullPath") String sortBy,
            @RequestParam(defaultValue = "ASC") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(ApiResponse.ok(
                topicService.searchTopics(keyword, educationLevel, subject, parentId, rootOnly, status, pageable)
        ));
    }

    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('TOPIC_READ')")
    @Operation(summary = "Lấy cây Topic phân tầng theo cấp học và môn học (phục vụ TreeSelect)")
    public ResponseEntity<ApiResponse<List<TopicTreeNodeResponse>>> getTopicTree(
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) String subject,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                topicService.getTopicTree(educationLevel, subject, includeArchived)
        ));
    }

    @GetMapping("/subjects")
    @PreAuthorize("hasAuthority('TOPIC_READ')")
    @Operation(summary = "Lấy danh sách môn học hiện có theo cấp học")
    public ResponseEntity<ApiResponse<List<String>>> listSubjects(
            @RequestParam(required = false) EducationLevel educationLevel
    ) {
        return ResponseEntity.ok(ApiResponse.ok(topicService.listSubjects(educationLevel)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('TOPIC_READ')")
    @Operation(summary = "Lấy chi tiết Topic theo UUID")
    public ResponseEntity<ApiResponse<TopicResponse>> getTopicById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(topicService.getTopicById(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('TOPIC_MANAGE')")
    @Operation(summary = "Cập nhật Topic phân tầng (chỉ ADMIN)")
    public ResponseEntity<ApiResponse<TopicResponse>> updateTopic(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTopicRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                topicService.updateTopic(id, request, principal),
                "Topic updated successfully"
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('TOPIC_MANAGE')")
    @Operation(summary = "Xóa mềm Topic (chỉ ADMIN; chặn nếu còn topic con hoặc câu hỏi/nhóm đang gắn)")
    public ResponseEntity<ApiResponse<Void>> deleteTopic(@PathVariable UUID id) {
        topicService.deleteTopic(id);
        return ResponseEntity.ok(ApiResponse.okMessage("Topic deleted successfully"));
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

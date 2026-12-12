package com.edu.exam.ocr.dto;

import com.edu.exam.content.model.ContentVisibility;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Tham số tùy chọn khi chuyển kết quả OCR sang Đề thi nháp (cho phép ghi đè metadata hoặc truyền JSON đã chỉnh sửa).
 */
public record ImportOcrExamRequest(
        @Size(max = 300, message = "Title must not exceed 300 characters")
        String titleOverride,

        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subjectOverride,

        @Size(max = 50, message = "Grade must not exceed 50 characters")
        String gradeOverride,

        ContentVisibility visibility,

        /** Nếu giáo viên đã rà soát/chỉnh sửa JSON kết quả OCR trên giao diện thì truyền vào đây. */
        Map<String, Object> examOverride
) {
}

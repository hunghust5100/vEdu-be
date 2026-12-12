package com.edu.exam.question.model;

import com.edu.exam.content.model.ContentBlock;
import java.util.List;

/**
 * Phương án lựa chọn (A/B/C/D), mệnh đề Đúng/Sai nhiều ý (a/b/c/d) hoặc thẻ đáp án kéo thả;
 * nội dung hỗ trợ văn bản, công thức LaTeX, ảnh, audio, video và bảng.
 */
public record QuestionOption(
        String key,
        List<ContentBlock> content
) {
}

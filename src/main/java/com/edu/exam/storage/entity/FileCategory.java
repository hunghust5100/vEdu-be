package com.edu.exam.storage.entity;

import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Phân loại tệp tin nghiệp vụ kèm tiền tố đường dẫn trên S3, whitelist MIME/đuôi tệp và giới hạn dung lượng.
 */
@Getter
@RequiredArgsConstructor
public enum FileCategory {

    EXAM_DOCUMENT(
            "exam-documents",
            100L * 1024 * 1024,
            Set.of("application/pdf", "image/png", "image/jpeg", "image/webp"),
            Set.of("pdf", "png", "jpg", "jpeg", "webp")
    ),
    OCR_IMAGE(
            "exam-ocr-images",
            20L * 1024 * 1024,
            Set.of("image/png", "image/jpeg", "image/webp"),
            Set.of("png", "jpg", "jpeg", "webp")
    ),
    USER_AVATAR(
            "user-avatars",
            5L * 1024 * 1024,
            Set.of("image/png", "image/jpeg", "image/webp"),
            Set.of("png", "jpg", "jpeg", "webp")
    ),
    ATTACHMENT(
            "attachments",
            50L * 1024 * 1024,
            Set.of(
                    "application/pdf",
                    "image/png",
                    "image/jpeg",
                    "image/webp",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            ),
            Set.of("pdf", "png", "jpg", "jpeg", "webp", "docx")
    ),
    EXPORT_FILE(
            "exports",
            100L * 1024 * 1024,
            Set.of(
                    "application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/json",
                    "application/zip"
            ),
            Set.of("pdf", "docx", "json", "zip")
    ),
    MEDIA_IMAGE(
            "media/images",
            20L * 1024 * 1024,
            Set.of("image/png", "image/jpeg", "image/webp", "image/gif"),
            Set.of("png", "jpg", "jpeg", "webp", "gif")
    ),
    MEDIA_AUDIO(
            "media/audio",
            50L * 1024 * 1024,
            Set.of("audio/mpeg", "audio/wav", "audio/ogg", "audio/mp4", "audio/webm"),
            Set.of("mp3", "wav", "ogg", "m4a", "weba")
    ),
    MEDIA_VIDEO(
            "media/video",
            200L * 1024 * 1024,
            Set.of("video/mp4", "video/webm", "video/ogg"),
            Set.of("mp4", "webm", "ogv")
    ),
    COMMENT_ATTACHMENT(
            "comment-attachments",
            10L * 1024 * 1024,
            Set.of("image/png", "image/jpeg", "image/webp"),
            Set.of("png", "jpg", "jpeg", "webp")
    ),
    LESSON_MATERIAL(
            "lesson-materials",
            100L * 1024 * 1024,
            Set.of(
                    "application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "image/png",
                    "image/jpeg",
                    "image/webp"
            ),
            Set.of("pdf", "docx", "pptx", "xlsx", "png", "jpg", "jpeg", "webp")
    ),
    SUBMISSION_ATTACHMENT(
            "submission-attachments",
            20L * 1024 * 1024,
            Set.of("image/png", "image/jpeg", "image/webp", "application/pdf"),
            Set.of("png", "jpg", "jpeg", "webp", "pdf")
    );

    private final String keyPrefix;
    private final long maxSizeBytes;
    private final Set<String> allowedContentTypes;
    private final Set<String> allowedExtensions;
}

package com.edu.exam.storage.service;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.user.entity.UserRole;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Kiểm tra tính hợp lệ, phân quyền theo nhóm tệp, chuẩn hóa tên tệp, xác thực magic bytes và tính SHA-256.
 */
@Service
@RequiredArgsConstructor
public class FileValidationService {

    private static final int MAX_FILENAME_LENGTH = 255;
    private static final int HEADER_INSPECTION_BYTES = 32;
    private static final int STREAM_BUFFER_SIZE = 8192;

    private static final Map<String, String> EXTENSION_TO_MIME = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("json", "application/json"),
            Map.entry("zip", "application/zip"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("ogg", "audio/ogg"),
            Map.entry("m4a", "audio/mp4"),
            Map.entry("weba", "audio/webm"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("webm", "video/webm"),
            Map.entry("ogv", "video/ogg")
    );

    private final StorageProperties storageProperties;

    public record ValidatedFileInfo(
            String sanitizedFilename,
            String extension,
            String normalizedContentType
    ) {
    }

    public void validateRoleCategoryAccess(UserPrincipal actor, FileCategory category) {
        if (actor != null
                && actor.getRole() == UserRole.STUDENT
                && category != FileCategory.USER_AVATAR
                && category != FileCategory.COMMENT_ATTACHMENT
                && category != FileCategory.SUBMISSION_ATTACHMENT) {
            throw new AppException(
                    ErrorCode.FILE_CATEGORY_NOT_ALLOWED,
                    "Students are only allowed to upload USER_AVATAR, COMMENT_ATTACHMENT, or SUBMISSION_ATTACHMENT files"
            );
        }
    }

    public long resolveEffectiveMaxSizeBytes(FileCategory category) {
        return Math.min(category.getMaxSizeBytes(), storageProperties.getMaxFileSizeBytes());
    }

    public void validateFileSize(long sizeBytes, FileCategory category) {
        if (sizeBytes <= 0) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }
        long maxSize = resolveEffectiveMaxSizeBytes(category);
        if (sizeBytes > maxSize) {
            throw new AppException(
                    ErrorCode.FILE_TOO_LARGE,
                    String.format("File size %d bytes exceeds maximum allowed %d bytes for category %s",
                            sizeBytes, maxSize, category.name())
            );
        }
    }

    public ValidatedFileInfo validateMetadata(
            String rawFilename,
            String rawContentType,
            long sizeBytes,
            FileCategory category
    ) {
        if (category == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "File category is required");
        }
        validateFileSize(sizeBytes, category);

        String sanitizedFilename = sanitizeFilename(rawFilename);
        String extension = extractExtension(sanitizedFilename);
        if (!category.getAllowedExtensions().contains(extension)) {
            throw new AppException(
                    ErrorCode.FILE_UNSUPPORTED_TYPE,
                    String.format("File extension '.%s' is not allowed for category %s", extension, category.name())
            );
        }

        String expectedMimeForExt = EXTENSION_TO_MIME.get(extension);
        String normalizedContentType = normalizeContentType(rawContentType, expectedMimeForExt);
        if (!category.getAllowedContentTypes().contains(normalizedContentType)) {
            throw new AppException(
                    ErrorCode.FILE_UNSUPPORTED_TYPE,
                    String.format("Content type '%s' is not allowed for category %s",
                            normalizedContentType, category.name())
            );
        }
        if (expectedMimeForExt != null && !expectedMimeForExt.equals(normalizedContentType)) {
            throw new AppException(
                    ErrorCode.FILE_UNSUPPORTED_TYPE,
                    String.format("Content type '%s' does not match file extension '.%s'",
                            normalizedContentType, extension)
            );
        }

        return new ValidatedFileInfo(sanitizedFilename, extension, normalizedContentType);
    }

    /**
     * Đọc luồng tệp theo khối nhỏ (không nạp toàn bộ vào RAM) để vừa xác thực magic bytes vừa tính SHA-256.
     */
    public String validateMagicBytesAndComputeSha256(InputStream inputStream, String expectedContentType) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] header = new byte[HEADER_INSPECTION_BYTES];
            int headerRead = 0;
            long totalBytes = 0;

            byte[] buffer = new byte[STREAM_BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                if (headerRead < HEADER_INSPECTION_BYTES) {
                    int toCopy = Math.min(bytesRead, HEADER_INSPECTION_BYTES - headerRead);
                    System.arraycopy(buffer, 0, header, headerRead, toCopy);
                    headerRead += toCopy;
                }
                digest.update(buffer, 0, bytesRead);
                totalBytes += bytesRead;
            }

            if (totalBytes == 0) {
                throw new AppException(ErrorCode.FILE_EMPTY);
            }

            if (!matchesMagicBytes(header, headerRead, expectedContentType)) {
                throw new AppException(
                        ErrorCode.FILE_UNSUPPORTED_TYPE,
                        String.format("File content signature does not match declared type '%s'", expectedContentType)
                );
            }

            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Failed to read uploaded file stream", ex);
        }
    }

    public String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new AppException(ErrorCode.FILE_INVALID_NAME, "Filename must not be blank");
        }

        String candidate = rawFilename.trim();
        int lastSlash = Math.max(candidate.lastIndexOf('/'), candidate.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            candidate = candidate.substring(lastSlash + 1);
        }

        StringBuilder cleaned = new StringBuilder(candidate.length());
        for (int i = 0; i < candidate.length(); i++) {
            char ch = candidate.charAt(i);
            if (!Character.isISOControl(ch) && ch != '\0') {
                cleaned.append(ch);
            }
        }

        String sanitized = cleaned.toString().trim();
        while (sanitized.contains("..")) {
            sanitized = sanitized.replace("..", ".");
        }

        if (sanitized.isBlank() || ".".equals(sanitized) || sanitized.startsWith(".")) {
            throw new AppException(ErrorCode.FILE_INVALID_NAME, "Invalid filename");
        }

        if (sanitized.length() > MAX_FILENAME_LENGTH) {
            int dotIndex = sanitized.lastIndexOf('.');
            if (dotIndex > 0 && dotIndex < sanitized.length() - 1) {
                String ext = sanitized.substring(dotIndex);
                int maxBase = MAX_FILENAME_LENGTH - ext.length();
                if (maxBase <= 0) {
                    throw new AppException(ErrorCode.FILE_INVALID_NAME, "File extension is too long");
                }
                sanitized = sanitized.substring(0, maxBase) + ext;
            } else {
                sanitized = sanitized.substring(0, MAX_FILENAME_LENGTH);
            }
        }

        return sanitized;
    }

    private String extractExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == filename.length() - 1) {
            throw new AppException(ErrorCode.FILE_INVALID_NAME, "Filename must include a valid extension");
        }
        return filename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeContentType(String rawContentType, String fallbackMime) {
        if (rawContentType == null || rawContentType.isBlank()) {
            if (fallbackMime != null) {
                return fallbackMime;
            }
            throw new AppException(ErrorCode.FILE_UNSUPPORTED_TYPE, "Content type is required");
        }

        String mime = rawContentType.trim().toLowerCase(Locale.ROOT);
        int semicolonIdx = mime.indexOf(';');
        if (semicolonIdx >= 0) {
            mime = mime.substring(0, semicolonIdx).trim();
        }
        if ("image/jpg".equals(mime)) {
            return "image/jpeg";
        }
        if ("audio/mp3".equals(mime)) {
            return "audio/mpeg";
        }
        if ("audio/x-wav".equals(mime) || "audio/wave".equals(mime)) {
            return "audio/wav";
        }
        if ("audio/x-m4a".equals(mime)) {
            return "audio/mp4";
        }
        if ("application/octet-stream".equals(mime) && fallbackMime != null) {
            return fallbackMime;
        }
        return mime;
    }

    private boolean matchesMagicBytes(byte[] header, int length, String contentType) {
        return switch (contentType) {
            case "application/pdf" -> length >= 5
                    && header[0] == 0x25 // %
                    && header[1] == 0x50 // P
                    && header[2] == 0x44 // D
                    && header[3] == 0x46 // F
                    && header[4] == 0x2D; // -
            case "image/png" -> length >= 8
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 0x50
                    && header[2] == 0x4E
                    && header[3] == 0x47
                    && header[4] == 0x0D
                    && header[5] == 0x0A
                    && header[6] == 0x1A
                    && header[7] == 0x0A;
            case "image/jpeg" -> length >= 3
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;
            case "image/webp" -> length >= 12
                    && header[0] == 0x52 // R
                    && header[1] == 0x49 // I
                    && header[2] == 0x46 // F
                    && header[3] == 0x46 // F
                    && header[8] == 0x57 // W
                    && header[9] == 0x45 // E
                    && header[10] == 0x42 // B
                    && header[11] == 0x50; // P
            case "image/gif" -> length >= 6
                    && header[0] == 0x47 // G
                    && header[1] == 0x49 // I
                    && header[2] == 0x46 // F
                    && header[3] == 0x38 // 8
                    && (header[4] == 0x37 || header[4] == 0x39) // 7 or 9
                    && header[5] == 0x61; // a
            case "audio/mpeg" -> (length >= 3
                    && header[0] == 0x49 // I
                    && header[1] == 0x44 // D
                    && header[2] == 0x33) // 3
                    || (length >= 2
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xE0) == 0xE0);
            case "audio/wav" -> length >= 12
                    && header[0] == 0x52 // R
                    && header[1] == 0x49 // I
                    && header[2] == 0x46 // F
                    && header[3] == 0x46 // F
                    && header[8] == 0x57 // W
                    && header[9] == 0x41 // A
                    && header[10] == 0x56 // V
                    && header[11] == 0x45; // E
            case "audio/ogg", "video/ogg" -> length >= 4
                    && header[0] == 0x4F // O
                    && header[1] == 0x67 // g
                    && header[2] == 0x67 // g
                    && header[3] == 0x53; // S
            case "audio/mp4", "video/mp4" -> length >= 8
                    && header[4] == 0x66 // f
                    && header[5] == 0x74 // t
                    && header[6] == 0x79 // y
                    && header[7] == 0x70; // p
            case "audio/webm", "video/webm" -> length >= 4
                    && (header[0] & 0xFF) == 0x1A
                    && (header[1] & 0xFF) == 0x45
                    && (header[2] & 0xFF) == 0xDF
                    && (header[3] & 0xFF) == 0xA3;
            case "application/zip",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
                    length >= 4
                            && header[0] == 0x50
                            && header[1] == 0x4B
                            && ((header[2] == 0x03 && header[3] == 0x04)
                            || (header[2] == 0x05 && header[3] == 0x06));
            case "application/json" -> isJsonStart(header, length);
            default -> false;
        };
    }

    private boolean isJsonStart(byte[] header, int length) {
        int i = 0;
        if (length >= 3
                && (header[0] & 0xFF) == 0xEF
                && (header[1] & 0xFF) == 0xBB
                && (header[2] & 0xFF) == 0xBF) {
            i = 3;
        }
        while (i < length && Character.isWhitespace(header[i] & 0xFF)) {
            i++;
        }
        return i < length && (header[i] == '{' || header[i] == '[');
    }
}

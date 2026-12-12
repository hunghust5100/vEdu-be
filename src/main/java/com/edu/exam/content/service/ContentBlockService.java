package com.edu.exam.content.service;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentBlock.AudioBlock;
import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.content.model.ContentBlock.MathBlock;
import com.edu.exam.content.model.ContentBlock.TableBlock;
import com.edu.exam.content.model.ContentBlock.TableCell;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentBlock.VideoBlock;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Xác thực, chuẩn hóa, trích xuất văn bản/chỗ khuyết và gắn Presigned URL động cho {@link ContentBlock}.
 */
@Service
@RequiredArgsConstructor
public class ContentBlockService {

    private static final int MAX_TABLE_NESTING_DEPTH = 2;
    private static final int MAX_PLAIN_TEXT_LENGTH = 4000;
    private static final Pattern BLANK_PLACEHOLDER_PATTERN = Pattern.compile("\\[\\[blank:([A-Za-z0-9_-]+)]]");
    private static final Set<String> ALLOWED_IMAGE_KINDS = Set.of(
            "figure", "graph", "diagram", "photo", "table_image", "other"
    );

    private final FileStorageService fileStorageService;

    /**
     * Chuẩn hóa danh sách block (xóa {@code resolvedUrl} tạm thời để không lưu URL hết hạn vào DB),
     * đồng thời gom toàn bộ {@code fileId} media cần kiểm chứng vào {@code mediaPrefixCollector}.
     */
    public List<ContentBlock> normalizeAndCollectMedia(
            List<ContentBlock> blocks,
            boolean required,
            String fieldName,
            Map<UUID, String> mediaPrefixCollector
    ) {
        if (blocks == null || blocks.isEmpty()) {
            if (required) {
                throw new AppException(ErrorCode.CONTENT_INVALID, fieldName + " must contain at least one content block");
            }
            return List.of();
        }
        return normalizeRecursive(blocks, fieldName, mediaPrefixCollector, 0);
    }

    public void validateCollectedMedia(Map<UUID, String> mediaPrefixCollector, UserPrincipal actor) {
        if (mediaPrefixCollector != null && !mediaPrefixCollector.isEmpty()) {
            fileStorageService.validateAccessibleMediaFiles(mediaPrefixCollector, actor);
        }
    }

    public List<ContentBlock> normalizeAndValidateSingle(
            List<ContentBlock> blocks,
            boolean required,
            String fieldName,
            UserPrincipal actor
    ) {
        Map<UUID, String> mediaRefs = new LinkedHashMap<>();
        List<ContentBlock> normalized = normalizeAndCollectMedia(blocks, required, fieldName, mediaRefs);
        validateCollectedMedia(mediaRefs, actor);
        return normalized;
    }

    /**
     * Trích xuất toàn bộ placeholder {@code [[blank:<key>]]} theo thứ tự xuất hiện trong {@link ContentBlock}.
     */
    public List<String> extractBlankKeys(List<ContentBlock> blocks) {
        List<String> keys = new ArrayList<>();
        if (blocks == null || blocks.isEmpty()) {
            return keys;
        }
        collectBlankKeys(blocks, keys);
        return keys;
    }

    /**
     * Trích xuất văn bản thuần từ mảng {@link ContentBlock} phục vụ lưu cột {@code plain_text} tìm kiếm LIKE.
     */
    public String extractPlainText(List<ContentBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        appendPlainText(blocks, sb);
        String collapsed = sb.toString().replaceAll("\\s+", " ").trim();
        if (collapsed.length() > MAX_PLAIN_TEXT_LENGTH) {
            return collapsed.substring(0, MAX_PLAIN_TEXT_LENGTH);
        }
        return collapsed;
    }

    public void collectFileIds(List<ContentBlock> blocks, Set<UUID> sink) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        for (ContentBlock block : blocks) {
            if (block == null) {
                continue;
            }
            switch (block) {
                case ImageBlock img -> {
                    if (img.fileId() != null) {
                        sink.add(img.fileId());
                    }
                }
                case AudioBlock audio -> {
                    if (audio.fileId() != null) {
                        sink.add(audio.fileId());
                    }
                }
                case VideoBlock video -> {
                    if (video.fileId() != null) {
                        sink.add(video.fileId());
                    }
                    if (video.posterFileId() != null) {
                        sink.add(video.posterFileId());
                    }
                }
                case TableBlock table -> {
                    if (table.rows() != null) {
                        for (List<TableCell> row : table.rows()) {
                            if (row != null) {
                                for (TableCell cell : row) {
                                    if (cell != null) {
                                        collectFileIds(cell.content(), sink);
                                    }
                                }
                            }
                        }
                    }
                }
                case TextBlock ignored -> {
                }
                case MathBlock ignored -> {
                }
            }
        }
    }

    public Map<UUID, String> resolveUrls(Collection<UUID> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return Map.of();
        }
        return fileStorageService.resolvePresignedUrls(fileIds, null);
    }

    public Map<UUID, String> resolveUrls(Collection<UUID> fileIds, Duration ttl) {
        if (fileIds == null || fileIds.isEmpty()) {
            return Map.of();
        }
        return fileStorageService.resolvePresignedUrls(fileIds, ttl);
    }

    public List<ContentBlock> enrichMediaUrls(List<ContentBlock> blocks, Map<UUID, String> resolvedUrls) {
        if (blocks == null || blocks.isEmpty() || resolvedUrls == null || resolvedUrls.isEmpty()) {
            return blocks;
        }
        List<ContentBlock> result = new ArrayList<>(blocks.size());
        for (ContentBlock block : blocks) {
            if (block == null) {
                continue;
            }
            result.add(switch (block) {
                case ImageBlock img -> new ImageBlock(
                        img.fileId(),
                        img.src(),
                        img.fileId() != null ? resolvedUrls.get(img.fileId()) : img.resolvedUrl(),
                        img.alt(),
                        img.caption(),
                        img.kind(),
                        img.source()
                );
                case AudioBlock audio -> new AudioBlock(
                        audio.fileId(),
                        audio.src(),
                        audio.fileId() != null ? resolvedUrls.get(audio.fileId()) : audio.resolvedUrl(),
                        audio.label(),
                        audio.transcript(),
                        audio.durationSeconds()
                );
                case VideoBlock video -> new VideoBlock(
                        video.fileId(),
                        video.src(),
                        video.fileId() != null ? resolvedUrls.get(video.fileId()) : video.resolvedUrl(),
                        video.posterFileId(),
                        video.posterFileId() != null ? resolvedUrls.get(video.posterFileId()) : video.posterResolvedUrl(),
                        video.label(),
                        video.caption(),
                        video.durationSeconds()
                );
                case TableBlock table -> enrichTable(table, resolvedUrls);
                case TextBlock text -> text;
                case MathBlock math -> math;
            });
        }
        return result;
    }

    public List<ContentBlock> resolveSingleBlockList(List<ContentBlock> blocks, boolean resolveMediaUrls) {
        if (!resolveMediaUrls || blocks == null || blocks.isEmpty()) {
            return blocks;
        }
        Set<UUID> fileIds = new LinkedHashSet<>();
        collectFileIds(blocks, fileIds);
        if (fileIds.isEmpty()) {
            return blocks;
        }
        return enrichMediaUrls(blocks, resolveUrls(fileIds));
    }

    private List<ContentBlock> normalizeRecursive(
            List<ContentBlock> blocks,
            String fieldName,
            Map<UUID, String> mediaPrefixCollector,
            int tableDepth
    ) {
        List<ContentBlock> normalized = new ArrayList<>(blocks.size());
        for (int i = 0; i < blocks.size(); i++) {
            ContentBlock block = blocks.get(i);
            String blockPath = fieldName + "[" + i + "]";
            if (block == null) {
                throw new AppException(ErrorCode.CONTENT_INVALID, blockPath + " must not be null");
            }
            normalized.add(switch (block) {
                case TextBlock text -> normalizeText(text, blockPath);
                case MathBlock math -> normalizeMath(math, blockPath);
                case ImageBlock img -> normalizeImage(img, blockPath, mediaPrefixCollector);
                case AudioBlock audio -> normalizeAudio(audio, blockPath, mediaPrefixCollector);
                case VideoBlock video -> normalizeVideo(video, blockPath, mediaPrefixCollector);
                case TableBlock table -> normalizeTable(table, blockPath, mediaPrefixCollector, tableDepth);
            });
        }
        return normalized;
    }

    private TextBlock normalizeText(TextBlock text, String path) {
        if (text.text() == null || text.text().isBlank()) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + ".text must not be blank");
        }
        return new TextBlock(text.text());
    }

    private MathBlock normalizeMath(MathBlock math, String path) {
        if (math.latex() == null || math.latex().isBlank()) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + ".latex must not be blank");
        }
        return new MathBlock(math.latex().trim());
    }

    private ImageBlock normalizeImage(ImageBlock img, String path, Map<UUID, String> mediaPrefixCollector) {
        String src = trimToNull(img.src());
        if (img.fileId() == null && src == null) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + " requires either fileId or src");
        }
        String kind = trimToNull(img.kind());
        if (kind != null && !ALLOWED_IMAGE_KINDS.contains(kind)) {
            throw new AppException(
                    ErrorCode.CONTENT_INVALID,
                    path + ".kind must be one of " + ALLOWED_IMAGE_KINDS
            );
        }
        if (img.fileId() != null) {
            registerMediaPrefix(mediaPrefixCollector, img.fileId(), "image/", path + ".fileId");
        }
        return new ImageBlock(
                img.fileId(),
                src,
                null,
                trimToNull(img.alt()),
                trimToNull(img.caption()),
                kind,
                img.source()
        );
    }

    private AudioBlock normalizeAudio(AudioBlock audio, String path, Map<UUID, String> mediaPrefixCollector) {
        String src = trimToNull(audio.src());
        if (audio.durationSeconds() != null && audio.durationSeconds() < 0) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + ".durationSeconds must be non-negative");
        }
        if (audio.fileId() != null) {
            registerMediaPrefix(mediaPrefixCollector, audio.fileId(), "audio/", path + ".fileId");
        }
        return new AudioBlock(
                audio.fileId(),
                src,
                null,
                trimToNull(audio.label()),
                trimToNull(audio.transcript()),
                audio.durationSeconds()
        );
    }

    private VideoBlock normalizeVideo(VideoBlock video, String path, Map<UUID, String> mediaPrefixCollector) {
        String src = trimToNull(video.src());
        if (video.fileId() == null && src == null) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + " requires either fileId or src");
        }
        if (video.durationSeconds() != null && video.durationSeconds() < 0) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + ".durationSeconds must be non-negative");
        }
        if (video.fileId() != null) {
            registerMediaPrefix(mediaPrefixCollector, video.fileId(), "video/", path + ".fileId");
        }
        if (video.posterFileId() != null) {
            registerMediaPrefix(mediaPrefixCollector, video.posterFileId(), "image/", path + ".posterFileId");
        }
        return new VideoBlock(
                video.fileId(),
                src,
                null,
                video.posterFileId(),
                null,
                trimToNull(video.label()),
                trimToNull(video.caption()),
                video.durationSeconds()
        );
    }

    private TableBlock normalizeTable(
            TableBlock table,
            String path,
            Map<UUID, String> mediaPrefixCollector,
            int tableDepth
    ) {
        if (tableDepth >= MAX_TABLE_NESTING_DEPTH) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + " exceeds maximum table nesting depth");
        }
        if (table.rows() == null || table.rows().isEmpty()) {
            throw new AppException(ErrorCode.CONTENT_INVALID, path + ".rows must not be empty");
        }

        List<List<TableCell>> normalizedRows = new ArrayList<>(table.rows().size());
        for (int r = 0; r < table.rows().size(); r++) {
            List<TableCell> row = table.rows().get(r);
            if (row == null || row.isEmpty()) {
                throw new AppException(ErrorCode.CONTENT_INVALID, path + ".rows[" + r + "] must not be empty");
            }
            List<TableCell> normalizedCells = new ArrayList<>(row.size());
            for (int c = 0; c < row.size(); c++) {
                TableCell cell = row.get(c);
                String cellPath = path + ".rows[" + r + "][" + c + "]";
                if (cell == null) {
                    throw new AppException(ErrorCode.CONTENT_INVALID, cellPath + " must not be null");
                }
                if (cell.colSpan() != null && cell.colSpan() < 1) {
                    throw new AppException(ErrorCode.CONTENT_INVALID, cellPath + ".colSpan must be >= 1");
                }
                if (cell.rowSpan() != null && cell.rowSpan() < 1) {
                    throw new AppException(ErrorCode.CONTENT_INVALID, cellPath + ".rowSpan must be >= 1");
                }
                List<ContentBlock> cellContent = cell.content() == null || cell.content().isEmpty()
                        ? List.of()
                        : normalizeRecursive(cell.content(), cellPath + ".content", mediaPrefixCollector, tableDepth + 1);
                normalizedCells.add(new TableCell(cellContent, cell.colSpan(), cell.rowSpan()));
            }
            normalizedRows.add(normalizedCells);
        }

        return new TableBlock(trimToNull(table.caption()), Boolean.TRUE.equals(table.header()), normalizedRows);
    }

    private void registerMediaPrefix(
            Map<UUID, String> collector,
            UUID fileId,
            String expectedPrefix,
            String path
    ) {
        String existing = collector.putIfAbsent(fileId, expectedPrefix);
        if (existing != null && !existing.equals(expectedPrefix)) {
            throw new AppException(
                    ErrorCode.MEDIA_REFERENCE_INVALID,
                    path + " references file '" + fileId + "' with conflicting media types"
            );
        }
    }

    private TableBlock enrichTable(TableBlock table, Map<UUID, String> resolvedUrls) {
        if (table.rows() == null) {
            return table;
        }
        List<List<TableCell>> enrichedRows = new ArrayList<>(table.rows().size());
        for (List<TableCell> row : table.rows()) {
            List<TableCell> enrichedCells = new ArrayList<>(row.size());
            for (TableCell cell : row) {
                enrichedCells.add(new TableCell(
                        enrichMediaUrls(cell.content(), resolvedUrls),
                        cell.colSpan(),
                        cell.rowSpan()
                ));
            }
            enrichedRows.add(enrichedCells);
        }
        return new TableBlock(table.caption(), table.header(), enrichedRows);
    }

    private void collectBlankKeys(List<ContentBlock> blocks, List<String> keys) {
        for (ContentBlock block : blocks) {
            if (block instanceof TextBlock text && text.text() != null) {
                Matcher matcher = BLANK_PLACEHOLDER_PATTERN.matcher(text.text());
                while (matcher.find()) {
                    keys.add(matcher.group(1));
                }
            } else if (block instanceof TableBlock table && table.rows() != null) {
                for (List<TableCell> row : table.rows()) {
                    if (row != null) {
                        for (TableCell cell : row) {
                            if (cell != null && cell.content() != null) {
                                collectBlankKeys(cell.content(), keys);
                            }
                        }
                    }
                }
            }
        }
    }

    private void appendPlainText(List<ContentBlock> blocks, StringBuilder sb) {
        for (ContentBlock block : blocks) {
            if (block == null) {
                continue;
            }
            switch (block) {
                case TextBlock text -> appendToken(sb, text.text());
                case MathBlock math -> appendToken(sb, math.latex());
                case ImageBlock img -> {
                    appendToken(sb, img.caption());
                    appendToken(sb, img.alt());
                }
                case AudioBlock audio -> {
                    appendToken(sb, audio.label());
                    appendToken(sb, audio.transcript());
                }
                case VideoBlock video -> {
                    appendToken(sb, video.label());
                    appendToken(sb, video.caption());
                }
                case TableBlock table -> {
                    appendToken(sb, table.caption());
                    if (table.rows() != null) {
                        for (List<TableCell> row : table.rows()) {
                            if (row != null) {
                                for (TableCell cell : row) {
                                    if (cell != null && cell.content() != null) {
                                        appendPlainText(cell.content(), sb);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void appendToken(StringBuilder sb, String value) {
        if (value != null && !value.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(value.trim());
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

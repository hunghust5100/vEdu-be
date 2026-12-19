package com.edu.exam.ocr.service;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentBlock.AudioBlock;
import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.content.model.ContentBlock.MathBlock;
import com.edu.exam.content.model.ContentBlock.TableBlock;
import com.edu.exam.content.model.ContentBlock.TableCell;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentBlock.VideoBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.OcrFlags;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.CreateExamSectionRequest;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamItemSourceMode;
import com.edu.exam.exam.dto.ExamSectionItemInput;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.ocr.dto.ImportOcrExamRequest;
import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.DragDropBlank;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import com.edu.exam.questiongroup.dto.GroupQuestionInput;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Chuyển đổi JSON đề thi chuẩn {@code exam.schema.json} v1.0 do {@code ai-service} xuất ra
 * thành {@code Exam} + {@code ExamSection} + {@code QuestionGroup} + {@code Question} trong {@code backend-service},
 * đồng thời tự động tải các ảnh hình vẽ đã cắt từ {@code ai-service} và lưu bền vững sang MinIO/S3.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcrExamImporter {

    private final AiServiceClient aiServiceClient;
    private final FileStorageService fileStorageService;
    private final ExamService examService;

    public record PreparedOcrExamImport(
            CreateExamRequest createRequest,
            List<UUID> uploadedImageFileIds
    ) {
    }

    /**
     * Tải trước các ảnh hình vẽ đã cắt từ {@code ai-service} và lưu lên MinIO/S3 NGOÀI transaction DB.
     */
    public PreparedOcrExamImport prepareImport(
            Map<String, Object> ocrExamJson,
            UUID aiJobId,
            UUID sourceFileId,
            String fallbackTitle,
            ImportOcrExamRequest overrides,
            UserPrincipal actor
    ) {
        if (ocrExamJson == null || ocrExamJson.isEmpty()) {
            throw new AppException(ErrorCode.OCR_IMPORT_INVALID, "OCR exam JSON payload is empty");
        }

        ImportContext ctx = new ImportContext(aiJobId, actor.getId(), new LinkedHashMap<>());

        Map<String, Object> meta = asMap(ocrExamJson.get("meta"));
        String title = firstNonBlank(
                overrides != null ? overrides.titleOverride() : null,
                asString(meta.get("title")),
                fallbackTitle,
                "Đề thi nhập từ OCR"
        );
        String subject = firstNonBlank(
                overrides != null ? overrides.subjectOverride() : null,
                asString(meta.get("subject"))
        );
        String grade = firstNonBlank(
                overrides != null ? overrides.gradeOverride() : null,
                asString(meta.get("grade"))
        );
        ContentVisibility visibility = overrides != null && overrides.visibility() != null
                ? overrides.visibility()
                : ContentVisibility.PRIVATE;

        List<ContentBlock> instructions = parseContentBlocks(meta.get("instructions"), ctx);
        List<ContentBlock> closing = parseContentBlocks(ocrExamJson.get("closing"), ctx);

        List<Map<String, Object>> rawSections = asMapList(ocrExamJson.get("sections"));
        List<CreateExamSectionRequest> sections = new ArrayList<>(rawSections.size());
        for (Map<String, Object> rawSection : rawSections) {
            sections.add(parseSection(rawSection, subject, grade, visibility, ctx));
        }

        CreateExamRequest createRequest = new CreateExamRequest(
                title,
                subject,
                grade,
                asString(meta.get("examType")),
                asString(meta.get("examCode")),
                asString(meta.get("schoolYear")),
                asString(meta.get("organization")),
                firstNonBlank(asString(meta.get("language")), "vi"),
                asPositiveInt(meta.get("durationMinutes")),
                asBigDecimal(meta.get("totalPoints")),
                instructions.isEmpty() ? null : instructions,
                closing.isEmpty() ? null : closing,
                sourceFileId,
                asPositiveInt(meta.get("sourcePages")),
                visibility,
                sections
        );

        List<UUID> uploadedIds = ctx.uploadedImagesBySrc().values().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return new PreparedOcrExamImport(createRequest, uploadedIds);
    }

    public ExamFullResponse persistPreparedImport(PreparedOcrExamImport prepared, UserPrincipal actor) {
        return examService.createExam(prepared.createRequest(), actor);
    }

    public void compensateUploadedImages(Collection<UUID> uploadedImageFileIds, UserPrincipal actor) {
        if (uploadedImageFileIds == null || uploadedImageFileIds.isEmpty()) {
            return;
        }
        for (UUID fileId : uploadedImageFileIds) {
            try {
                fileStorageService.deleteFile(fileId, actor);
            } catch (RuntimeException cleanupEx) {
                log.warn("Failed to compensate uploaded OCR image fileId={}: {}", fileId, cleanupEx.getMessage());
            }
        }
    }

    public ExamFullResponse importExam(
            Map<String, Object> ocrExamJson,
            UUID aiJobId,
            UUID sourceFileId,
            String fallbackTitle,
            ImportOcrExamRequest overrides,
            UserPrincipal actor
    ) {
        PreparedOcrExamImport prepared = prepareImport(
                ocrExamJson, aiJobId, sourceFileId, fallbackTitle, overrides, actor
        );
        try {
            return persistPreparedImport(prepared, actor);
        } catch (RuntimeException ex) {
            compensateUploadedImages(prepared.uploadedImageFileIds(), actor);
            throw ex;
        }
    }

    private CreateExamSectionRequest parseSection(
            Map<String, Object> rawSection,
            String defaultSubject,
            String defaultGrade,
            ContentVisibility visibility,
            ImportContext ctx
    ) {
        List<ContentBlock> intro = parseContentBlocks(rawSection.get("introduction"), ctx);
        List<Map<String, Object>> rawItems = asMapList(rawSection.get("items"));
        List<ExamSectionItemInput> items = new ArrayList<>(rawItems.size());

        for (Map<String, Object> rawItem : rawItems) {
            String itemType = asString(rawItem.get("type"));
            if ("group".equalsIgnoreCase(itemType)) {
                CreateQuestionGroupRequest groupReq = parseQuestionGroup(
                        rawItem, defaultSubject, defaultGrade, visibility, ctx
                );
                items.add(new ExamSectionItemInput(
                        ExamItemSourceMode.NEW_QUESTION_GROUP,
                        null,
                        null,
                        null,
                        groupReq,
                        null,
                        asString(rawItem.get("label")),
                        asBigDecimal(rawItem.get("points"))
                ));
            } else {
                CreateQuestionRequest questionReq = parseQuestion(
                        rawItem, defaultSubject, defaultGrade, visibility, ctx
                );
                items.add(new ExamSectionItemInput(
                        ExamItemSourceMode.NEW_QUESTION,
                        null,
                        questionReq,
                        null,
                        null,
                        asString(rawItem.get("number")),
                        null,
                        asBigDecimal(rawItem.get("points"))
                ));
            }
        }

        return new CreateExamSectionRequest(
                asString(rawSection.get("label")),
                asString(rawSection.get("title")),
                intro.isEmpty() ? null : intro,
                asBigDecimal(rawSection.get("points")),
                parseSourceReference(rawSection.get("source")),
                items
        );
    }

    private CreateQuestionGroupRequest parseQuestionGroup(
            Map<String, Object> rawGroup,
            String defaultSubject,
            String defaultGrade,
            ContentVisibility visibility,
            ImportContext ctx
    ) {
        List<ContentBlock> intro = parseContentBlocks(rawGroup.get("introduction"), ctx);
        if (intro.isEmpty()) {
            String fallbackText = firstNonBlank(asString(rawGroup.get("title")), asString(rawGroup.get("label")), "Nhóm câu hỏi");
            intro = List.of(new TextBlock(fallbackText));
        }

        List<Map<String, Object>> rawQuestions = asMapList(rawGroup.get("questions"));
        List<GroupQuestionInput> children = new ArrayList<>(rawQuestions.size());
        for (Map<String, Object> rawQ : rawQuestions) {
            CreateQuestionRequest childReq = parseQuestion(rawQ, defaultSubject, defaultGrade, visibility, ctx);
            children.add(new GroupQuestionInput(null, childReq, asBigDecimal(rawQ.get("points"))));
        }

        return new CreateQuestionGroupRequest(
                asString(rawGroup.get("label")),
                asString(rawGroup.get("title")),
                intro,
                asBigDecimal(rawGroup.get("points")),
                defaultSubject,
                defaultGrade,
                null,
                List.of(),
                QuestionGroupStatus.DRAFT,
                visibility,
                parseSourceReference(rawGroup.get("source")),
                children
        );
    }

    private CreateQuestionRequest parseQuestion(
            Map<String, Object> rawQ,
            String defaultSubject,
            String defaultGrade,
            ContentVisibility visibility,
            ImportContext ctx
    ) {
        String rawType = asString(rawQ.get("type"));
        if (rawType == null) {
            throw new AppException(ErrorCode.OCR_IMPORT_INVALID, "OCR question is missing required field 'type'");
        }

        List<ContentBlock> content = parseContentBlocks(rawQ.get("content"), ctx);
        if (content.isEmpty()) {
            throw new AppException(ErrorCode.OCR_IMPORT_INVALID, "OCR question is missing content blocks");
        }
        List<ContentBlock> solution = parseContentBlocks(rawQ.get("solution"), ctx);
        List<String> tags = asStringList(rawQ.get("tags"));
        BigDecimal points = asBigDecimal(rawQ.get("points"));
        SourceReference sourceMeta = parseSourceReference(rawQ.get("source"));
        OcrFlags ocrFlags = parseOcrFlags(rawQ.get("flags"));
        Map<String, Object> rawAnswer = asMap(rawQ.get("answer"));

        QuestionType type;
        QuestionPayload payload;
        QuestionAnswer answer;

        switch (rawType.trim().toLowerCase(Locale.ROOT)) {
            case "single_choice" -> {
                type = QuestionType.SINGLE_CHOICE;
                List<QuestionOption> options = parseOptions(rawQ.get("options"), ctx);
                payload = new QuestionPayload.SingleChoicePayload(options, true);
                String key = asString(rawAnswer.get("key"));
                answer = key != null ? new QuestionAnswer.SingleChoiceAnswer(key) : null;
            }
            case "multiple_choice" -> {
                type = QuestionType.MULTIPLE_CHOICE;
                List<QuestionOption> options = parseOptions(rawQ.get("options"), ctx);
                payload = new QuestionPayload.MultipleChoicePayload(options, true, false);
                List<String> keys = asStringList(rawAnswer.get("keys"));
                answer = !keys.isEmpty() ? new QuestionAnswer.MultipleChoiceAnswer(keys) : null;
            }
            case "true_false", "true_false_multi" -> {
                List<Map<String, Object>> rawStatements = asMapList(rawQ.get("statements"));
                if (!rawStatements.isEmpty()) {
                    type = QuestionType.TRUE_FALSE_MULTI;
                    List<QuestionOption> statements = parseOptions(rawStatements, ctx);
                    payload = new QuestionPayload.TrueFalseMultiPayload(statements);
                    Map<String, Object> rawValues = asMap(rawAnswer.get("values"));
                    if (!rawValues.isEmpty()) {
                        Map<String, Boolean> boolValues = new LinkedHashMap<>();
                        for (Map.Entry<String, Object> entry : rawValues.entrySet()) {
                            if (entry.getValue() instanceof Boolean b) {
                                boolValues.put(entry.getKey(), b);
                            }
                        }
                        answer = !boolValues.isEmpty() ? new QuestionAnswer.TrueFalseMultiAnswer(boolValues) : null;
                    } else {
                        answer = null;
                    }
                } else {
                    type = QuestionType.TRUE_FALSE;
                    payload = new QuestionPayload.TrueFalsePayload("Đúng", "Sai");
                    Boolean value = rawAnswer.get("value") instanceof Boolean b ? b : null;
                    answer = value != null ? new QuestionAnswer.TrueFalseAnswer(value) : null;
                }
            }
            case "short_answer" -> {
                type = QuestionType.SHORT_ANSWER;
                payload = new QuestionPayload.ShortAnswerPayload(false, true, null, null);
                String value = asScalarString(rawAnswer.get("value"));
                List<String> acceptable = asScalarStringList(rawAnswer.get("acceptable"));
                String unit = asString(rawAnswer.get("unit"));
                answer = value != null ? new QuestionAnswer.ShortAnswerAnswer(value, acceptable, unit) : null;
            }
            case "essay" -> {
                type = QuestionType.ESSAY;
                List<EssayPart> parts = parseEssayParts(rawQ.get("parts"), ctx);
                List<EssayRubricItem> rubric = parseEssayRubric(rawQ.get("rubric"), ctx);
                payload = new QuestionPayload.EssayPayload(parts, rubric, null);
                List<ContentBlock> answerContent = parseContentBlocks(rawAnswer.get("content"), ctx);
                answer = !answerContent.isEmpty() ? new QuestionAnswer.EssayAnswer(answerContent) : null;
            }
            case "drag_and_drop" -> {
                type = QuestionType.DRAG_AND_DROP;
                List<DragDropBlank> blanks = parseDragDropBlanks(rawQ.get("blanks"));
                List<QuestionOption> choices = parseOptions(rawQ.get("choices"), ctx);
                boolean allowReuse = Boolean.TRUE.equals(rawQ.get("allowReuseChoice"));
                payload = new QuestionPayload.DragAndDropPayload(blanks, choices, allowReuse);
                Map<String, Object> rawMappings = asMap(rawAnswer.get("mappings"));
                if (!rawMappings.isEmpty()) {
                    Map<String, String> mappings = new LinkedHashMap<>();
                    for (Map.Entry<String, Object> entry : rawMappings.entrySet()) {
                        String val = asScalarString(entry.getValue());
                        if (val != null) {
                            mappings.put(entry.getKey(), val);
                        }
                    }
                    answer = !mappings.isEmpty() ? new QuestionAnswer.DragAndDropAnswer(mappings) : null;
                } else {
                    answer = null;
                }
            }
            default -> throw new AppException(
                    ErrorCode.OCR_IMPORT_INVALID,
                    "Unsupported OCR question type: '" + rawType + "'"
            );
        }

        return new CreateQuestionRequest(
                type,
                content,
                payload,
                answer,
                solution.isEmpty() ? null : solution,
                points,
                defaultSubject,
                defaultGrade,
                null,
                null,
                tags,
                QuestionStatus.DRAFT,
                visibility,
                sourceMeta,
                ocrFlags
        );
    }

    private List<ContentBlock> parseContentBlocks(Object raw, ImportContext ctx) {
        List<Map<String, Object>> list = asMapList(raw);
        if (list.isEmpty()) {
            return List.of();
        }
        List<ContentBlock> blocks = new ArrayList<>(list.size());
        for (Map<String, Object> map : list) {
            String blockType = asString(map.get("type"));
            if (blockType == null) {
                continue;
            }
            switch (blockType.trim().toLowerCase(Locale.ROOT)) {
                case "text" -> {
                    String text = asString(map.get("text"));
                    if (text != null) {
                        blocks.add(new TextBlock(text));
                    }
                }
                case "math" -> {
                    String latex = asString(map.get("latex"));
                    if (latex != null) {
                        blocks.add(new MathBlock(latex));
                    }
                }
                case "image" -> {
                    String src = asString(map.get("src"));
                    UUID fileId = parseUuid(map.get("fileId"));
                    if (fileId == null && src != null) {
                        fileId = syncCroppedImageToStorage(src, ctx);
                    }
                    if (fileId != null || src != null) {
                        blocks.add(new ImageBlock(
                                fileId,
                                src,
                                null,
                                asString(map.get("alt")),
                                asString(map.get("caption")),
                                asString(map.get("kind")),
                                parseSourceReference(map.get("source"))
                        ));
                    }
                }
                case "audio" -> blocks.add(new AudioBlock(
                        parseUuid(map.get("fileId")),
                        asString(map.get("src")),
                        null,
                        asString(map.get("label")),
                        asString(map.get("transcript")),
                        asNonNegativeInt(map.get("durationSeconds"))
                ));
                case "video" -> {
                    UUID fileId = parseUuid(map.get("fileId"));
                    String src = asString(map.get("src"));
                    if (fileId != null || src != null) {
                        blocks.add(new VideoBlock(
                                fileId,
                                src,
                                null,
                                parseUuid(map.get("posterFileId")),
                                null,
                                asString(map.get("label")),
                                asString(map.get("caption")),
                                asNonNegativeInt(map.get("durationSeconds"))
                        ));
                    }
                }
                case "table" -> {
                    TableBlock table = parseTableBlock(map, ctx);
                    if (table != null) {
                        blocks.add(table);
                    }
                }
                default -> log.debug("Ignoring unknown OCR content block type '{}'", blockType);
            }
        }
        return blocks;
    }

    private TableBlock parseTableBlock(Map<String, Object> map, ImportContext ctx) {
        if (!(map.get("rows") instanceof List<?> rawRows) || rawRows.isEmpty()) {
            return null;
        }
        List<List<TableCell>> rows = new ArrayList<>(rawRows.size());
        for (Object rowObj : rawRows) {
            if (!(rowObj instanceof List<?> rawCells) || rawCells.isEmpty()) {
                continue;
            }
            List<TableCell> cells = new ArrayList<>(rawCells.size());
            for (Object cellObj : rawCells) {
                Map<String, Object> cellMap = asMap(cellObj);
                cells.add(new TableCell(
                        parseContentBlocks(cellMap.get("content"), ctx),
                        asPositiveInt(cellMap.get("colSpan")),
                        asPositiveInt(cellMap.get("rowSpan"))
                ));
            }
            if (!cells.isEmpty()) {
                rows.add(cells);
            }
        }
        if (rows.isEmpty()) {
            return null;
        }
        return new TableBlock(asString(map.get("caption")), Boolean.TRUE.equals(map.get("header")), rows);
    }

    private UUID syncCroppedImageToStorage(String src, ImportContext ctx) {
        if (ctx.aiJobId() == null) {
            return null;
        }
        if (ctx.uploadedImagesBySrc().containsKey(src)) {
            return ctx.uploadedImagesBySrc().get(src);
        }

        int slashIdx = Math.max(src.lastIndexOf('/'), src.lastIndexOf('\\'));
        String filename = slashIdx >= 0 ? src.substring(slashIdx + 1) : src;
        if (filename.isBlank()) {
            return null;
        }

        Optional<byte[]> imageBytes = aiServiceClient.downloadJobImage(ctx.aiJobId(), filename);
        if (imageBytes.isEmpty()) {
            ctx.uploadedImagesBySrc().put(src, null);
            return null;
        }

        try {
            FileResponse uploaded = fileStorageService.uploadInternalBytes(
                    imageBytes.get(),
                    filename,
                    inferImageContentType(filename),
                    FileCategory.OCR_IMAGE,
                    FileVisibility.PRIVATE,
                    ctx.ownerId()
            );
            ctx.uploadedImagesBySrc().put(src, uploaded.id());
            return uploaded.id();
        } catch (RuntimeException ex) {
            log.warn("Failed to persist cropped OCR image '{}' into MinIO/S3: {}", src, ex.getMessage());
            ctx.uploadedImagesBySrc().put(src, null);
            return null;
        }
    }

    private List<QuestionOption> parseOptions(Object raw, ImportContext ctx) {
        List<Map<String, Object>> list = asMapList(raw);
        List<QuestionOption> options = new ArrayList<>(list.size());
        for (Map<String, Object> item : list) {
            String key = asString(item.get("key"));
            List<ContentBlock> content = parseContentBlocks(item.get("content"), ctx);
            if (key != null && !content.isEmpty()) {
                options.add(new QuestionOption(key, content));
            }
        }
        return options;
    }

    private List<DragDropBlank> parseDragDropBlanks(Object raw) {
        List<Map<String, Object>> list = asMapList(raw);
        List<DragDropBlank> blanks = new ArrayList<>(list.size());
        for (Map<String, Object> item : list) {
            String key = asString(item.get("key"));
            if (key != null) {
                blanks.add(new DragDropBlank(key, asString(item.get("label")), asString(item.get("hint"))));
            }
        }
        return blanks;
    }

    private List<EssayPart> parseEssayParts(Object raw, ImportContext ctx) {
        List<Map<String, Object>> list = asMapList(raw);
        List<EssayPart> parts = new ArrayList<>(list.size());
        for (Map<String, Object> item : list) {
            String label = asString(item.get("label"));
            List<ContentBlock> content = parseContentBlocks(item.get("content"), ctx);
            if (label != null && !content.isEmpty()) {
                List<ContentBlock> answer = parseContentBlocks(item.get("answer"), ctx);
                List<ContentBlock> solution = parseContentBlocks(item.get("solution"), ctx);
                parts.add(new EssayPart(
                        label,
                        content,
                        asBigDecimal(item.get("points")),
                        answer.isEmpty() ? null : answer,
                        solution.isEmpty() ? null : solution,
                        parseSourceReference(item.get("source"))
                ));
            }
        }
        return parts;
    }

    private List<EssayRubricItem> parseEssayRubric(Object raw, ImportContext ctx) {
        List<Map<String, Object>> list = asMapList(raw);
        List<EssayRubricItem> rubric = new ArrayList<>(list.size());
        for (Map<String, Object> item : list) {
            List<ContentBlock> criterion = parseContentBlocks(item.get("criterion"), ctx);
            if (!criterion.isEmpty()) {
                rubric.add(new EssayRubricItem(criterion, asBigDecimal(item.get("points"))));
            }
        }
        return rubric;
    }

    private SourceReference parseSourceReference(Object raw) {
        Map<String, Object> map = asMap(raw);
        if (map.isEmpty()) {
            return null;
        }
        List<Integer> pages = new ArrayList<>();
        if (map.get("pages") instanceof List<?> rawPages) {
            for (Object p : rawPages) {
                if (p instanceof Number n) {
                    pages.add(n.intValue());
                }
            }
        }
        List<Double> bbox = new ArrayList<>();
        if (map.get("bbox") instanceof List<?> rawBbox) {
            for (Object b : rawBbox) {
                if (b instanceof Number n) {
                    bbox.add(n.doubleValue());
                }
            }
        }
        return new SourceReference(pages.isEmpty() ? null : pages, bbox.isEmpty() ? null : bbox);
    }

    private OcrFlags parseOcrFlags(Object raw) {
        Map<String, Object> map = asMap(raw);
        if (map.isEmpty()) {
            return null;
        }
        Boolean needsReview = map.get("needsReview") instanceof Boolean b ? b : null;
        List<String> warnings = asStringList(map.get("warnings"));
        Double confidence = map.get("confidence") instanceof Number n ? n.doubleValue() : null;
        return new OcrFlags(needsReview, warnings.isEmpty() ? null : warnings, confidence);
    }

    private String inferImageContentType(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object obj) {
        if (obj instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    private List<Map<String, Object>> asMapList(Object obj) {
        if (!(obj instanceof List<?> list)) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>(list.size());
        for (Object item : list) {
            Map<String, Object> map = asMap(item);
            if (!map.isEmpty()) {
                out.add(map);
            }
        }
        return out;
    }

    private String asString(Object obj) {
        if (obj instanceof String s) {
            String trimmed = s.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }

    private String asScalarString(Object obj) {
        if (obj == null) {
            return null;
        }
        String text = String.valueOf(obj).trim();
        return text.isEmpty() ? null : text;
    }

    private List<String> asStringList(Object obj) {
        if (!(obj instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            String s = asString(item);
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }

    private List<String> asScalarStringList(Object obj) {
        if (!(obj instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            String s = asScalarString(item);
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }

    private Integer asPositiveInt(Object obj) {
        if (obj instanceof Number n) {
            int val = n.intValue();
            return val >= 1 ? val : null;
        }
        return null;
    }

    private Integer asNonNegativeInt(Object obj) {
        if (obj instanceof Number n) {
            int val = n.intValue();
            return val >= 0 ? val : null;
        }
        return null;
    }

    private BigDecimal asBigDecimal(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof BigDecimal bd) {
            return bd;
        }
        if (obj instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(obj).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private UUID parseUuid(Object obj) {
        String s = asString(obj);
        if (s == null) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return null;
    }

    private record ImportContext(
            UUID aiJobId,
            UUID ownerId,
            Map<String, UUID> uploadedImagesBySrc
    ) {
    }
}

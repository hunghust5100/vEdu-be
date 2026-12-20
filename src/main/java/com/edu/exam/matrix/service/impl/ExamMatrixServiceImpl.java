package com.edu.exam.matrix.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.CreateExamSectionRequest;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamItemSourceMode;
import com.edu.exam.exam.dto.ExamSectionItemInput;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.matrix.dto.CreateExamMatrixRequest;
import com.edu.exam.matrix.dto.ExamMatrixCellResponse;
import com.edu.exam.matrix.dto.ExamMatrixResponse;
import com.edu.exam.matrix.dto.ExamMatrixSectionResponse;
import com.edu.exam.matrix.dto.ExamMatrixSummaryResponse;
import com.edu.exam.matrix.dto.GeneratedExamFromMatrixResponse;
import com.edu.exam.matrix.dto.GenerateFromInlineMatrixRequest;
import com.edu.exam.matrix.dto.GenerateFromSavedMatrixRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityResponse;
import com.edu.exam.matrix.dto.MatrixBankSummaryResponse;
import com.edu.exam.matrix.dto.MatrixCellDefinition;
import com.edu.exam.matrix.dto.MatrixPreviewGroupResponse;
import com.edu.exam.matrix.dto.MatrixPreviewItemResponse;
import com.edu.exam.matrix.dto.MatrixPreviewResponse;
import com.edu.exam.matrix.dto.MatrixPreviewSectionResponse;
import com.edu.exam.matrix.dto.MatrixSectionDefinition;
import com.edu.exam.matrix.dto.UpdateExamMatrixRequest;
import com.edu.exam.matrix.entity.ExamMatrix;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import com.edu.exam.matrix.repository.ExamMatrixRepository;
import com.edu.exam.matrix.repository.ExamMatrixSpecification;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.GroupCandidate;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.SingleQuestionCandidate;
import com.edu.exam.matrix.service.ExamMatrixSelector;
import com.edu.exam.matrix.service.ExamMatrixSelector.ExpectedMatrixStats;
import com.edu.exam.matrix.service.ExamMatrixSelector.MatrixSelectionInput;
import com.edu.exam.matrix.service.ExamMatrixSelector.MatrixSelectionResult;
import com.edu.exam.matrix.service.ExamMatrixSelector.SelectedItem;
import com.edu.exam.matrix.service.ExamMatrixSelector.SelectedSection;
import com.edu.exam.matrix.service.ExamMatrixService;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.UserRole;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ Quản lý Mẫu Ma trận & Sinh Đề thi (No-FK, Hybrid ID, JSONB,
 * bảo vệ media mẫu {@code PUBLIC}, xử lý mềm {@code Topic} đã xóa, chống trùng chéo & không rút lẻ câu con).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamMatrixServiceImpl implements ExamMatrixService {

    private static final int SUMMARY_PREVIEW_MAX_LENGTH = 240;
    private static final SecureRandom SEED_GENERATOR = new SecureRandom();

    private final ExamMatrixRepository examMatrixRepository;
    private final MatrixCandidateQueryRepository candidateQueryRepository;
    private final ExamMatrixSelector examMatrixSelector;
    private final ExamService examService;
    private final QuestionRepository questionRepository;
    private final QuestionGroupRepository questionGroupRepository;
    private final QuestionMapper questionMapper;
    private final TopicService topicService;
    private final ContentBlockService contentBlockService;
    private final FileStorageService fileStorageService;
    private final NumericIdGenerator numericIdGenerator;

    @Override
    @Transactional
    public ExamMatrixResponse createMatrix(CreateExamMatrixRequest request, UserPrincipal actor) {
        examMatrixSelector.validateMatrixDefinition(request.sections());
        validateActiveTopics(request.sections());

        ContentVisibility visibility = request.visibility() != null
                ? request.visibility()
                : ContentVisibility.PRIVATE;

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> instructions = normalizeBlocks(request.instructions(), "instructions", mediaCollector);
        List<ContentBlock> closing = normalizeBlocks(request.closing(), "closing", mediaCollector);
        List<MatrixSectionDefinition> normalizedSections = normalizeSectionBlocks(request.sections(), mediaCollector);

        contentBlockService.validateCollectedMedia(mediaCollector, actor);
        if (visibility == ContentVisibility.PUBLIC) {
            fileStorageService.assertAllPublicMediaFiles(mediaCollector.keySet());
        }

        ExpectedMatrixStats stats = examMatrixSelector.computeExpectedStats(normalizedSections);

        ExamMatrix matrix = ExamMatrix.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM_MATRIX))
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .subject(trimToNull(request.subject()))
                .grade(trimToNull(request.grade()))
                .examType(trimToNull(request.examType()))
                .schoolYear(trimToNull(request.schoolYear()))
                .organization(trimToNull(request.organization()))
                .language(request.language() != null && !request.language().isBlank()
                        ? request.language().trim()
                        : "vi")
                .durationMinutes(request.durationMinutes())
                .totalPoints(request.totalPoints())
                .instructions(instructions)
                .closing(closing)
                .sections(normalizedSections)
                .expectedSingleQuestions(stats.expectedSingleQuestions())
                .expectedGroupCount(stats.expectedGroupCount())
                .expectedTotalQuestionsMin(stats.expectedTotalQuestionsMin())
                .expectedTotalQuestionsMax(stats.expectedTotalQuestionsMax())
                .status(ExamMatrixStatus.ACTIVE)
                .visibility(visibility)
                .ownerId(actor.getId())
                .build();

        ExamMatrix saved = examMatrixRepository.save(matrix);
        return buildDetailResponse(saved, true);
    }

    @Override
    public PageResponse<ExamMatrixSummaryResponse> searchMatrices(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            ExamMatrixStatus status,
            ContentVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Page<ExamMatrix> page = examMatrixRepository.findAll(
                ExamMatrixSpecification.withFilters(
                        keyword,
                        numericId,
                        subject,
                        grade,
                        examType,
                        status,
                        visibility,
                        ownerId,
                        actor.getId(),
                        canManageAll(actor)
                ),
                pageable
        );

        return PageResponse.from(page, this::toSummaryResponse);
    }

    @Override
    public ExamMatrixResponse getMatrixById(UUID id, boolean resolveMediaUrls, UserPrincipal actor) {
        ExamMatrix matrix = findNonDeletedOrThrow(id);
        assertCanRead(matrix, actor);
        return buildDetailResponse(matrix, resolveMediaUrls);
    }

    @Override
    public ExamMatrixResponse getMatrixByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor) {
        ExamMatrix matrix = examMatrixRepository.findByNumericIdAndStatusNot(numericId, ExamMatrixStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.EXAM_MATRIX_NOT_FOUND,
                        "Exam matrix not found with numericId: " + numericId
                ));
        assertCanRead(matrix, actor);
        return buildDetailResponse(matrix, resolveMediaUrls);
    }

    @Override
    @Transactional
    public ExamMatrixResponse updateMatrix(UUID id, UpdateExamMatrixRequest request, UserPrincipal actor) {
        ExamMatrix existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);

        if (request.status() == ExamMatrixStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete an exam matrix");
        }

        examMatrixSelector.validateMatrixDefinition(request.sections());
        validateActiveTopics(request.sections());

        ContentVisibility targetVisibility = request.visibility() != null
                ? request.visibility()
                : existing.getVisibility();

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> instructions = normalizeBlocks(request.instructions(), "instructions", mediaCollector);
        List<ContentBlock> closing = normalizeBlocks(request.closing(), "closing", mediaCollector);
        List<MatrixSectionDefinition> normalizedSections = normalizeSectionBlocks(request.sections(), mediaCollector);

        contentBlockService.validateCollectedMedia(mediaCollector, actor);
        if (targetVisibility == ContentVisibility.PUBLIC) {
            fileStorageService.assertAllPublicMediaFiles(mediaCollector.keySet());
        }

        ExpectedMatrixStats stats = examMatrixSelector.computeExpectedStats(normalizedSections);

        existing.setTitle(request.title().trim());
        existing.setDescription(trimToNull(request.description()));
        existing.setSubject(trimToNull(request.subject()));
        existing.setGrade(trimToNull(request.grade()));
        existing.setExamType(trimToNull(request.examType()));
        existing.setSchoolYear(trimToNull(request.schoolYear()));
        existing.setOrganization(trimToNull(request.organization()));
        if (request.language() != null && !request.language().isBlank()) {
            existing.setLanguage(request.language().trim());
        }
        existing.setDurationMinutes(request.durationMinutes());
        existing.setTotalPoints(request.totalPoints());
        existing.setInstructions(instructions);
        existing.setClosing(closing);
        existing.setSections(normalizedSections);
        existing.setExpectedSingleQuestions(stats.expectedSingleQuestions());
        existing.setExpectedGroupCount(stats.expectedGroupCount());
        existing.setExpectedTotalQuestionsMin(stats.expectedTotalQuestionsMin());
        existing.setExpectedTotalQuestionsMax(stats.expectedTotalQuestionsMax());
        if (request.status() != null) {
            existing.setStatus(request.status());
        }
        existing.setVisibility(targetVisibility);

        ExamMatrix saved = examMatrixRepository.save(existing);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public ExamMatrixResponse cloneMatrix(UUID id, UserPrincipal actor) {
        ExamMatrix source = findNonDeletedOrThrow(id);
        assertCanRead(source, actor);

        ExamMatrix cloned = ExamMatrix.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM_MATRIX))
                .title(source.getTitle() + " (Copy)")
                .description(source.getDescription())
                .subject(source.getSubject())
                .grade(source.getGrade())
                .examType(source.getExamType())
                .schoolYear(source.getSchoolYear())
                .organization(source.getOrganization())
                .language(source.getLanguage())
                .durationMinutes(source.getDurationMinutes())
                .totalPoints(source.getTotalPoints())
                .instructions(source.getInstructions())
                .closing(source.getClosing())
                .sections(source.getSections())
                .expectedSingleQuestions(source.getExpectedSingleQuestions())
                .expectedGroupCount(source.getExpectedGroupCount())
                .expectedTotalQuestionsMin(source.getExpectedTotalQuestionsMin())
                .expectedTotalQuestionsMax(source.getExpectedTotalQuestionsMax())
                .status(ExamMatrixStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(actor.getId())
                .build();

        ExamMatrix saved = examMatrixRepository.save(cloned);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public void deleteMatrix(UUID id, UserPrincipal actor) {
        ExamMatrix existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);
        existing.setStatus(ExamMatrixStatus.DELETED);
        existing.setDeletedAt(Instant.now());
        examMatrixRepository.save(existing);
    }

    @Override
    public MatrixBankSummaryResponse getBankSummary(
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            MatrixVisibilityScope visibilityScope,
            UserPrincipal actor
    ) {
        boolean manageAll = canManageAll(actor);
        Set<UUID> allowedTopicIds = null;
        if (topicId != null) {
            Map<UUID, TopicBriefResponse> found = topicService.findBriefsByIds(List.of(topicId));
            if (!found.containsKey(topicId)) {
                return new MatrixBankSummaryResponse(
                        0, Map.of(), 0, Map.of(),
                        0, Map.of(), 0, Map.of(), Map.of()
                );
            }
            allowedTopicIds = includeSubTopics ? topicService.resolveDescendantIds(topicId) : Set.of(topicId);
        }

        List<SingleQuestionCandidate> singles = candidateQueryRepository.findSingleQuestionCandidates(
                actor.getId(), manageAll, visibilityScope
        );
        List<GroupCandidate> groups = candidateQueryRepository.findQuestionGroupCandidates(
                actor.getId(), manageAll, visibilityScope
        );
        return examMatrixSelector.buildBankSummary(singles, groups, subject, grade, allowedTopicIds);
    }

    @Override
    public MatrixAvailabilityResponse checkSavedMatrixAvailability(
            UUID id,
            MatrixVisibilityScope visibilityScope,
            UserPrincipal actor
    ) {
        ExamMatrix matrix = findNonDeletedOrThrow(id);
        assertCanRead(matrix, actor);
        MatrixSelectionResult result = runSelection(
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getSections(),
                visibilityScope,
                null,
                null,
                nextSeed(),
                MatrixShortagePolicy.BEST_EFFORT,
                false,
                actor
        );
        return toAvailabilityResponse(result);
    }

    @Override
    public MatrixAvailabilityResponse checkInlineMatrixAvailability(
            MatrixAvailabilityRequest request,
            UserPrincipal actor
    ) {
        long seed = request.seed() != null ? request.seed() : nextSeed();
        MatrixSelectionResult result = runSelection(
                request.subject(),
                request.grade(),
                request.sections(),
                request.visibilityScope(),
                request.excludeQuestionIds(),
                request.excludeGroupIds(),
                seed,
                MatrixShortagePolicy.BEST_EFFORT,
                false,
                actor
        );
        return toAvailabilityResponse(result);
    }

    @Override
    public MatrixPreviewResponse previewSavedMatrix(
            UUID id,
            GenerateFromSavedMatrixRequest request,
            UserPrincipal actor
    ) {
        ExamMatrix matrix = findNonDeletedOrThrow(id);
        assertCanRead(matrix, actor);

        long seed = (request != null && request.seed() != null) ? request.seed() : nextSeed();
        MatrixVisibilityScope scope = request != null ? request.visibilityScope() : null;
        List<UUID> excludeQ = request != null ? request.excludeQuestionIds() : null;
        List<UUID> excludeG = request != null ? request.excludeGroupIds() : null;

        MatrixSelectionResult result = runSelection(
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getSections(),
                scope,
                excludeQ,
                excludeG,
                seed,
                MatrixShortagePolicy.BEST_EFFORT,
                false,
                actor
        );
        return buildPreviewResponse(result);
    }

    @Override
    public MatrixPreviewResponse previewInlineMatrix(
            MatrixAvailabilityRequest request,
            UserPrincipal actor
    ) {
        long seed = request.seed() != null ? request.seed() : nextSeed();
        MatrixSelectionResult result = runSelection(
                request.subject(),
                request.grade(),
                request.sections(),
                request.visibilityScope(),
                request.excludeQuestionIds(),
                request.excludeGroupIds(),
                seed,
                MatrixShortagePolicy.BEST_EFFORT,
                false,
                actor
        );
        return buildPreviewResponse(result);
    }

    @Override
    @Transactional
    public GeneratedExamFromMatrixResponse generateFromSavedMatrix(
            UUID id,
            GenerateFromSavedMatrixRequest request,
            UserPrincipal actor
    ) {
        ExamMatrix matrix = findNonDeletedOrThrow(id);
        assertCanRead(matrix, actor);

        long seed = (request != null && request.seed() != null) ? request.seed() : nextSeed();
        MatrixShortagePolicy policy = (request != null && request.shortagePolicy() != null)
                ? request.shortagePolicy()
                : MatrixShortagePolicy.STRICT;
        MatrixVisibilityScope scope = request != null ? request.visibilityScope() : null;
        List<UUID> excludeQ = request != null ? request.excludeQuestionIds() : null;
        List<UUID> excludeG = request != null ? request.excludeGroupIds() : null;

        MatrixSelectionResult result = runSelection(
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getSections(),
                scope,
                excludeQ,
                excludeG,
                seed,
                policy,
                true,
                actor
        );

        ensureNotEmptyExam(result);

        List<String> warnings = new ArrayList<>(result.warnings());
        BigDecimal requestedTotalPoints = (request != null && request.totalPoints() != null)
                ? request.totalPoints()
                : matrix.getTotalPoints();
        BigDecimal effectiveTotalPoints = requestedTotalPoints;
        if (policy == MatrixShortagePolicy.BEST_EFFORT && result.totalShortageItems() > 0 && requestedTotalPoints != null) {
            effectiveTotalPoints = null;
            warnings.add("totalPoints was cleared so the exam recalculates actual points from allocated items due to BEST_EFFORT shortage");
        }

        String title = (request != null && request.title() != null && !request.title().isBlank())
                ? request.title().trim()
                : matrix.getTitle();
        String examCode = request != null ? trimToNull(request.examCode()) : null;
        String schoolYear = (request != null && request.schoolYear() != null && !request.schoolYear().isBlank())
                ? request.schoolYear().trim()
                : matrix.getSchoolYear();
        Integer durationMinutes = (request != null && request.durationMinutes() != null)
                ? request.durationMinutes()
                : matrix.getDurationMinutes();
        ContentVisibility visibility = (request != null && request.visibility() != null)
                ? request.visibility()
                : ContentVisibility.PRIVATE;

        CreateExamRequest examRequest = buildCreateExamRequest(
                title,
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getExamType(),
                examCode,
                schoolYear,
                matrix.getOrganization(),
                matrix.getLanguage(),
                durationMinutes,
                effectiveTotalPoints,
                matrix.getInstructions(),
                matrix.getClosing(),
                visibility,
                result
        );

        ExamFullResponse exam = examService.createExamFromMatrix(examRequest, matrix.getId(), actor);
        return new GeneratedExamFromMatrixResponse(seed, exam, result.cellReports(), warnings);
    }

    @Override
    @Transactional
    public GeneratedExamFromMatrixResponse generateFromInlineMatrix(
            GenerateFromInlineMatrixRequest request,
            UserPrincipal actor
    ) {
        examMatrixSelector.validateMatrixDefinition(request.sections());

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> instructions = normalizeBlocks(request.instructions(), "instructions", mediaCollector);
        List<ContentBlock> closing = normalizeBlocks(request.closing(), "closing", mediaCollector);
        List<MatrixSectionDefinition> normalizedSections = normalizeSectionBlocks(request.sections(), mediaCollector);
        contentBlockService.validateCollectedMedia(mediaCollector, actor);

        long seed = request.seed() != null ? request.seed() : nextSeed();
        MatrixShortagePolicy policy = request.shortagePolicy() != null
                ? request.shortagePolicy()
                : MatrixShortagePolicy.STRICT;

        MatrixSelectionResult result = runSelection(
                request.subject(),
                request.grade(),
                normalizedSections,
                request.visibilityScope(),
                request.excludeQuestionIds(),
                request.excludeGroupIds(),
                seed,
                policy,
                true,
                actor
        );

        ensureNotEmptyExam(result);

        List<String> warnings = new ArrayList<>(result.warnings());
        BigDecimal effectiveTotalPoints = request.totalPoints();
        if (policy == MatrixShortagePolicy.BEST_EFFORT && result.totalShortageItems() > 0 && request.totalPoints() != null) {
            effectiveTotalPoints = null;
            warnings.add("totalPoints was cleared so the exam recalculates actual points from allocated items due to BEST_EFFORT shortage");
        }

        CreateExamRequest examRequest = buildCreateExamRequest(
                request.title().trim(),
                trimToNull(request.subject()),
                trimToNull(request.grade()),
                trimToNull(request.examType()),
                trimToNull(request.examCode()),
                trimToNull(request.schoolYear()),
                trimToNull(request.organization()),
                request.language() != null && !request.language().isBlank() ? request.language().trim() : "vi",
                request.durationMinutes(),
                effectiveTotalPoints,
                instructions,
                closing,
                request.visibility() != null ? request.visibility() : ContentVisibility.PRIVATE,
                result
        );

        ExamFullResponse exam = examService.createExamFromMatrix(examRequest, null, actor);
        return new GeneratedExamFromMatrixResponse(seed, exam, result.cellReports(), warnings);
    }

    private MatrixSelectionResult runSelection(
            String matrixSubject,
            String matrixGrade,
            List<MatrixSectionDefinition> sections,
            MatrixVisibilityScope visibilityScope,
            List<UUID> excludeQuestionIds,
            List<UUID> excludeGroupIds,
            long seed,
            MatrixShortagePolicy shortagePolicy,
            boolean throwOnStrictShortage,
            UserPrincipal actor
    ) {
        examMatrixSelector.validateMatrixDefinition(sections);

        Set<UUID> rootTopicIds = collectSectionTopicIds(sections);
        Map<UUID, TopicBriefResponse> topicsById = rootTopicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(rootTopicIds);

        Map<UUID, Set<UUID>> allowedTopicMap = new LinkedHashMap<>();
        boolean needsSinglePool = false;
        boolean needsGroupPool = false;

        for (MatrixSectionDefinition section : sections) {
            for (MatrixCellDefinition cell : section.cells()) {
                if (cell.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                    needsSinglePool = true;
                } else {
                    needsGroupPool = true;
                }
                if (cell.topicId() != null
                        && topicsById.containsKey(cell.topicId())
                        && cell.effectiveIncludeSubTopics()
                        && !allowedTopicMap.containsKey(cell.topicId())) {
                    allowedTopicMap.put(cell.topicId(), topicService.resolveDescendantIds(cell.topicId()));
                }
            }
        }

        boolean manageAll = canManageAll(actor);
        List<SingleQuestionCandidate> singles = needsSinglePool
                ? candidateQueryRepository.findSingleQuestionCandidates(actor.getId(), manageAll, visibilityScope)
                : List.of();
        List<GroupCandidate> groups = needsGroupPool
                ? candidateQueryRepository.findQuestionGroupCandidates(actor.getId(), manageAll, visibilityScope)
                : List.of();

        Set<UUID> excludeQ = excludeQuestionIds != null ? new LinkedHashSet<>(excludeQuestionIds) : Set.of();
        Set<UUID> excludeG = excludeGroupIds != null ? new LinkedHashSet<>(excludeGroupIds) : Set.of();

        return examMatrixSelector.select(new MatrixSelectionInput(
                matrixSubject,
                matrixGrade,
                sections,
                singles,
                groups,
                allowedTopicMap,
                topicsById,
                excludeQ,
                excludeG,
                seed,
                shortagePolicy,
                throwOnStrictShortage
        ));
    }

    private MatrixAvailabilityResponse toAvailabilityResponse(MatrixSelectionResult result) {
        return new MatrixAvailabilityResponse(
                result.feasible(),
                result.totalRequestedItems(),
                result.totalAllocatedItems(),
                result.totalShortageItems(),
                result.totalQuestions(),
                result.warnings(),
                result.cellReports()
        );
    }

    private MatrixPreviewResponse buildPreviewResponse(MatrixSelectionResult result) {
        Set<UUID> selectedQuestionIds = new LinkedHashSet<>();
        Set<UUID> selectedGroupIds = new LinkedHashSet<>();

        for (SelectedSection sec : result.sections()) {
            for (SelectedItem item : sec.items()) {
                if (item.itemKind() == MatrixItemKind.SINGLE_QUESTION && item.singleQuestion() != null) {
                    selectedQuestionIds.add(item.singleQuestion().id());
                } else if (item.itemKind() == MatrixItemKind.QUESTION_GROUP && item.questionGroup() != null) {
                    selectedGroupIds.add(item.questionGroup().id());
                }
            }
        }

        Map<UUID, Question> questionsById = selectedQuestionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(selectedQuestionIds, QuestionStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity()));

        Map<UUID, QuestionGroup> groupsById = selectedGroupIds.isEmpty()
                ? Map.of()
                : questionGroupRepository.findAllByIdInAndStatusNot(selectedGroupIds, QuestionGroupStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, Function.identity()));

        Set<UUID> topicIds = new LinkedHashSet<>();
        questionsById.values().forEach(q -> {
            if (q.getTopicId() != null) {
                topicIds.add(q.getTopicId());
            }
        });
        groupsById.values().forEach(g -> {
            if (g.getTopicId() != null) {
                topicIds.add(g.getTopicId());
            }
        });
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        List<MatrixPreviewSectionResponse> previewSections = new ArrayList<>(result.sections().size());
        for (SelectedSection sec : result.sections()) {
            List<MatrixPreviewItemResponse> previewItems = new ArrayList<>(sec.items().size());
            for (SelectedItem item : sec.items()) {
                QuestionSummaryResponse qSummary = null;
                MatrixPreviewGroupResponse gPreview = null;

                if (item.itemKind() == MatrixItemKind.SINGLE_QUESTION && item.singleQuestion() != null) {
                    Question q = questionsById.get(item.singleQuestion().id());
                    if (q != null) {
                        qSummary = questionMapper.toSummaryResponse(q, topicsById);
                    }
                } else if (item.itemKind() == MatrixItemKind.QUESTION_GROUP && item.questionGroup() != null) {
                    GroupCandidate gc = item.questionGroup();
                    QuestionGroup g = groupsById.get(gc.id());
                    if (g != null) {
                        String previewText = g.getPlainText();
                        if (previewText != null && previewText.length() > SUMMARY_PREVIEW_MAX_LENGTH) {
                            previewText = previewText.substring(0, SUMMARY_PREVIEW_MAX_LENGTH) + "...";
                        }
                        gPreview = new MatrixPreviewGroupResponse(
                                g.getId(),
                                g.getNumericId(),
                                g.getLabel(),
                                g.getTitle(),
                                previewText != null ? previewText : "",
                                g.getDefaultPoints(),
                                g.getSubject(),
                                g.getGrade(),
                                g.getTopicId() != null ? topicsById.get(g.getTopicId()) : null,
                                g.getTags() != null ? g.getTags() : List.of(),
                                g.getStatus(),
                                g.getVisibility(),
                                g.getOwnerId(),
                                gc.childCount(),
                                gc.averageDifficultyLevel(),
                                gc.computedDifficultyLevel(),
                                gc.difficultyDistribution(),
                                gc.childQuestionTypes()
                        );
                    }
                }

                previewItems.add(new MatrixPreviewItemResponse(
                        item.orderIndex(),
                        item.itemKind(),
                        item.displayNumber(),
                        item.displayLabel(),
                        item.pointsOverride(),
                        qSummary,
                        gPreview
                ));
            }
            MatrixSectionDefinition def = sec.definition();
            previewSections.add(new MatrixPreviewSectionResponse(
                    sec.sectionIndex(),
                    def.label(),
                    def.title(),
                    def.points(),
                    previewItems
            ));
        }

        return new MatrixPreviewResponse(
                result.seed(),
                result.feasible(),
                result.totalQuestions(),
                result.warnings(),
                result.cellReports(),
                previewSections
        );
    }

    private CreateExamRequest buildCreateExamRequest(
            String title,
            String subject,
            String grade,
            String examType,
            String examCode,
            String schoolYear,
            String organization,
            String language,
            Integer durationMinutes,
            BigDecimal totalPoints,
            List<ContentBlock> instructions,
            List<ContentBlock> closing,
            ContentVisibility visibility,
            MatrixSelectionResult result
    ) {
        List<CreateExamSectionRequest> examSections = new ArrayList<>(result.sections().size());
        for (SelectedSection sec : result.sections()) {
            MatrixSectionDefinition def = sec.definition();
            List<ExamSectionItemInput> itemInputs = new ArrayList<>(sec.items().size());
            for (SelectedItem item : sec.items()) {
                if (item.itemKind() == MatrixItemKind.SINGLE_QUESTION && item.singleQuestion() != null) {
                    itemInputs.add(new ExamSectionItemInput(
                            ExamItemSourceMode.EXISTING_QUESTION,
                            item.singleQuestion().id(),
                            null,
                            null,
                            null,
                            item.displayNumber(),
                            item.displayLabel(),
                            item.pointsOverride()
                    ));
                } else if (item.itemKind() == MatrixItemKind.QUESTION_GROUP && item.questionGroup() != null) {
                    itemInputs.add(new ExamSectionItemInput(
                            ExamItemSourceMode.EXISTING_QUESTION_GROUP,
                            null,
                            null,
                            item.questionGroup().id(),
                            null,
                            item.displayNumber(),
                            item.displayLabel(),
                            item.pointsOverride()
                    ));
                }
            }
            examSections.add(new CreateExamSectionRequest(
                    def.label(),
                    def.title(),
                    def.introduction(),
                    def.points(),
                    null,
                    itemInputs
            ));
        }

        return new CreateExamRequest(
                title,
                subject,
                grade,
                examType,
                examCode,
                schoolYear,
                organization,
                language,
                durationMinutes,
                totalPoints,
                instructions,
                closing,
                null,
                null,
                visibility,
                examSections
        );
    }

    private void ensureNotEmptyExam(MatrixSelectionResult result) {
        if (result.totalQuestions() <= 0) {
            throw new AppException(
                    ErrorCode.EXAM_MATRIX_INSUFFICIENT_QUESTIONS,
                    "No matching questions or question groups were allocated; cannot create an empty exam"
            );
        }
    }

    private ExamMatrixResponse buildDetailResponse(ExamMatrix matrix, boolean resolveMediaUrls) {
        List<MatrixSectionDefinition> sections = matrix.getSections() != null ? matrix.getSections() : List.of();
        Set<UUID> topicIds = collectSectionTopicIds(sections);
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            contentBlockService.collectFileIds(matrix.getInstructions(), fileIds);
            contentBlockService.collectFileIds(matrix.getClosing(), fileIds);
            for (MatrixSectionDefinition sec : sections) {
                contentBlockService.collectFileIds(sec.introduction(), fileIds);
            }
            resolvedUrls = contentBlockService.resolveUrls(fileIds);
        }

        Map<UUID, String> finalUrls = resolvedUrls;
        List<ExamMatrixSectionResponse> sectionResponses = new ArrayList<>(sections.size());
        for (MatrixSectionDefinition sec : sections) {
            List<ExamMatrixCellResponse> cellResponses = new ArrayList<>(sec.cells().size());
            for (MatrixCellDefinition cell : sec.cells()) {
                TopicBriefResponse topic = cell.topicId() != null ? topicsById.get(cell.topicId()) : null;
                boolean topicMissing = cell.topicId() != null && topic == null;
                QuestionDifficulty diff = cell.difficulty();
                cellResponses.add(new ExamMatrixCellResponse(
                        cell.itemKind(),
                        cell.count(),
                        cell.topicId(),
                        topic,
                        topicMissing,
                        cell.effectiveIncludeSubTopics(),
                        cell.effectiveInheritMatrixFilters(),
                        diff,
                        diff != null ? diff.getLevel() : null,
                        cell.questionTypes() != null ? cell.questionTypes() : List.of(),
                        cell.tags() != null ? cell.tags() : List.of(),
                        cell.effectiveRequireAnswer(),
                        cell.effectiveRequireSolution(),
                        cell.minGroupSize(),
                        cell.maxGroupSize(),
                        cell.effectiveGroupTypeMatchMode(),
                        cell.effectiveGroupDifficultyMatchMode(),
                        cell.pointsPerItem(),
                        cell.label()
                ));
            }
            sectionResponses.add(new ExamMatrixSectionResponse(
                    sec.label(),
                    sec.title(),
                    contentBlockService.enrichMediaUrls(sec.introduction(), finalUrls),
                    sec.points(),
                    sec.effectiveShuffleItems(),
                    sec.effectiveSortByDifficulty(),
                    sec.effectiveResetDisplayNumber(),
                    cellResponses
            ));
        }

        return new ExamMatrixResponse(
                matrix.getId(),
                matrix.getNumericId(),
                matrix.getTitle(),
                matrix.getDescription(),
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getExamType(),
                matrix.getSchoolYear(),
                matrix.getOrganization(),
                matrix.getLanguage(),
                matrix.getDurationMinutes(),
                matrix.getTotalPoints(),
                contentBlockService.enrichMediaUrls(matrix.getInstructions(), finalUrls),
                contentBlockService.enrichMediaUrls(matrix.getClosing(), finalUrls),
                sectionResponses,
                matrix.getExpectedSingleQuestions(),
                matrix.getExpectedGroupCount(),
                matrix.getExpectedTotalQuestionsMin(),
                matrix.getExpectedTotalQuestionsMax(),
                matrix.getStatus(),
                matrix.getVisibility(),
                matrix.getOwnerId(),
                matrix.getVersion(),
                matrix.getCreatedAt(),
                matrix.getUpdatedAt()
        );
    }

    private ExamMatrixSummaryResponse toSummaryResponse(ExamMatrix matrix) {
        int sectionCount = matrix.getSections() != null ? matrix.getSections().size() : 0;
        return new ExamMatrixSummaryResponse(
                matrix.getId(),
                matrix.getNumericId(),
                matrix.getTitle(),
                matrix.getDescription(),
                matrix.getSubject(),
                matrix.getGrade(),
                matrix.getExamType(),
                matrix.getSchoolYear(),
                matrix.getDurationMinutes(),
                matrix.getTotalPoints(),
                sectionCount,
                matrix.getExpectedSingleQuestions(),
                matrix.getExpectedGroupCount(),
                matrix.getExpectedTotalQuestionsMin(),
                matrix.getExpectedTotalQuestionsMax(),
                matrix.getStatus(),
                matrix.getVisibility(),
                matrix.getOwnerId(),
                matrix.getCreatedAt(),
                matrix.getUpdatedAt()
        );
    }

    private void validateActiveTopics(List<MatrixSectionDefinition> sections) {
        Set<UUID> topicIds = collectSectionTopicIds(sections);
        for (UUID topicId : topicIds) {
            topicService.requireActiveTopic(topicId);
        }
    }

    private Set<UUID> collectSectionTopicIds(List<MatrixSectionDefinition> sections) {
        Set<UUID> topicIds = new LinkedHashSet<>();
        if (sections == null) {
            return topicIds;
        }
        for (MatrixSectionDefinition sec : sections) {
            if (sec == null || sec.cells() == null) {
                continue;
            }
            for (MatrixCellDefinition cell : sec.cells()) {
                if (cell != null && cell.topicId() != null) {
                    topicIds.add(cell.topicId());
                }
            }
        }
        return topicIds;
    }

    private List<ContentBlock> normalizeBlocks(
            List<ContentBlock> blocks,
            String fieldName,
            Map<UUID, String> mediaCollector
    ) {
        if (blocks == null || blocks.isEmpty()) {
            return null;
        }
        return contentBlockService.normalizeAndCollectMedia(blocks, false, fieldName, mediaCollector);
    }

    private List<MatrixSectionDefinition> normalizeSectionBlocks(
            List<MatrixSectionDefinition> sections,
            Map<UUID, String> mediaCollector
    ) {
        List<MatrixSectionDefinition> result = new ArrayList<>(sections.size());
        for (int i = 0; i < sections.size(); i++) {
            MatrixSectionDefinition sec = sections.get(i);
            List<ContentBlock> intro = normalizeBlocks(
                    sec.introduction(), "sections[" + i + "].introduction", mediaCollector
            );
            List<MatrixCellDefinition> cleanCells = new ArrayList<>(sec.cells().size());
            for (MatrixCellDefinition cell : sec.cells()) {
                cleanCells.add(new MatrixCellDefinition(
                        cell.itemKind(),
                        cell.count(),
                        cell.topicId(),
                        cell.includeSubTopics(),
                        cell.inheritMatrixFilters(),
                        cell.difficulty(),
                        dedupeList(cell.questionTypes()),
                        normalizeTags(cell.tags()),
                        cell.requireAnswer(),
                        cell.requireSolution(),
                        cell.minGroupSize(),
                        cell.maxGroupSize(),
                        cell.groupTypeMatchMode(),
                        cell.groupDifficultyMatchMode(),
                        cell.pointsPerItem(),
                        trimToNull(cell.label())
                ));
            }
            result.add(new MatrixSectionDefinition(
                    trimToNull(sec.label()),
                    trimToNull(sec.title()),
                    intro,
                    sec.points(),
                    sec.shuffleItems(),
                    sec.sortByDifficulty(),
                    sec.resetDisplayNumber(),
                    cleanCells
            ));
        }
        return result;
    }

    private ExamMatrix findNonDeletedOrThrow(UUID id) {
        return examMatrixRepository.findByIdAndStatusNot(id, ExamMatrixStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_MATRIX_NOT_FOUND));
    }

    private void assertCanRead(ExamMatrix matrix, UserPrincipal actor) {
        if (canManageAll(actor)
                || matrix.getOwnerId().equals(actor.getId())
                || matrix.getVisibility() == ContentVisibility.PUBLIC) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this exam matrix");
    }

    private void assertCanModify(ExamMatrix matrix, UserPrincipal actor) {
        if (canManageAll(actor) || matrix.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to modify this exam matrix");
    }

    private boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private static long nextSeed() {
        return Math.abs(SEED_GENERATOR.nextLong());
    }

    private static <T> List<T> dedupeList(Collection<T> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        List<T> result = raw.stream().filter(java.util.Objects::nonNull).distinct().toList();
        return result.isEmpty() ? null : result;
    }

    private static List<String> normalizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return null;
        }
        List<String> result = rawTags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        return result.isEmpty() ? null : result;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

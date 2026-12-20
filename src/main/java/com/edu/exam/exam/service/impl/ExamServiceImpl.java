package com.edu.exam.exam.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exam.dto.AddExamSectionItemsBatchRequest;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.CreateExamSectionRequest;
import com.edu.exam.exam.dto.ExamDetailResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamSectionDetailResponse;
import com.edu.exam.exam.dto.ExamSectionItemDetailResponse;
import com.edu.exam.exam.dto.ExamSectionItemInput;
import com.edu.exam.exam.dto.ExamSectionSummaryResponse;
import com.edu.exam.exam.dto.ExamSummaryResponse;
import com.edu.exam.exam.dto.ReorderExamSectionItemsRequest;
import com.edu.exam.exam.dto.ReorderExamSectionsRequest;
import com.edu.exam.exam.dto.UpdateExamRequest;
import com.edu.exam.exam.dto.UpdateExamSectionRequest;
import com.edu.exam.exam.dto.UpdateExamStatusRequest;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamSectionItemType;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.exam.repository.ExamSpecification;
import com.edu.exam.exam.service.ExamDeletionHook;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.question.service.QuestionService;
import com.edu.exam.questiongroup.dto.QuestionGroupItemResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.questiongroup.service.QuestionGroupService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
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
 * Triển khai nghiệp vụ quản lý Đề thi, Thành phần đề thi và sắp xếp câu hỏi lẻ / nhóm câu hỏi
 * (100% No-FK, hỗ trợ Dual-Mode chọn từ ngân hàng hoặc tạo mới inline, batch-load không N+1).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final ExamSectionRepository examSectionRepository;
    private final ExamSectionItemRepository examSectionItemRepository;
    private final QuestionRepository questionRepository;
    private final QuestionGroupRepository questionGroupRepository;
    private final QuestionGroupItemRepository questionGroupItemRepository;
    private final QuestionService questionService;
    private final QuestionGroupService questionGroupService;
    private final QuestionMapper questionMapper;
    private final ContentBlockService contentBlockService;
    private final FileStorageService fileStorageService;
    private final NumericIdGenerator numericIdGenerator;
    private final TopicService topicService;
    private final List<ExamDeletionHook> examDeletionHooks;

    @Override
    @Transactional
    public ExamFullResponse createExam(CreateExamRequest request, UserPrincipal actor) {
        return createExamInternal(request, null, actor);
    }

    @Override
    @Transactional
    public ExamFullResponse createExamFromMatrix(CreateExamRequest request, UUID sourceMatrixId, UserPrincipal actor) {
        return createExamInternal(request, sourceMatrixId, actor);
    }

    private ExamFullResponse createExamInternal(CreateExamRequest request, UUID sourceMatrixId, UserPrincipal actor) {
        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> instructions = request.instructions() == null || request.instructions().isEmpty()
                ? null
                : contentBlockService.normalizeAndCollectMedia(request.instructions(), false, "instructions", mediaCollector);
        List<ContentBlock> closing = request.closing() == null || request.closing().isEmpty()
                ? null
                : contentBlockService.normalizeAndCollectMedia(request.closing(), false, "closing", mediaCollector);

        if (request.sourceFileId() != null) {
            mediaCollector.putIfAbsent(request.sourceFileId(), "");
        }
        contentBlockService.validateCollectedMedia(mediaCollector, actor);

        Exam exam = Exam.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM))
                .title(request.title().trim())
                .subject(trimToNull(request.subject()))
                .grade(trimToNull(request.grade()))
                .examType(trimToNull(request.examType()))
                .examCode(trimToNull(request.examCode()))
                .schoolYear(trimToNull(request.schoolYear()))
                .organization(trimToNull(request.organization()))
                .language(request.language() != null && !request.language().isBlank()
                        ? request.language().trim()
                        : "vi")
                .durationMinutes(request.durationMinutes())
                .totalPoints(request.totalPoints())
                .totalQuestions(0)
                .instructions(instructions)
                .closing(closing)
                .sourceFileId(request.sourceFileId())
                .sourcePages(request.sourcePages())
                .sourceMatrixId(sourceMatrixId)
                .status(ExamStatus.DRAFT)
                .visibility(request.visibility() != null ? request.visibility() : ContentVisibility.PRIVATE)
                .ownerId(actor.getId())
                .build();

        Exam savedExam = examRepository.save(exam);

        if (request.sections() != null && !request.sections().isEmpty()) {
            for (int i = 0; i < request.sections().size(); i++) {
                createSectionInternal(savedExam.getId(), i, request.sections().get(i), actor);
            }
            recalculateExamStats(savedExam, request.totalPoints() == null);
            savedExam = examRepository.save(savedExam);
        }

        return buildFullResponse(savedExam, true);
    }

    @Override
    public PageResponse<ExamSummaryResponse> searchExams(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            String examType,
            String examCode,
            String schoolYear,
            ExamStatus status,
            ContentVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Page<Exam> page = examRepository.findAll(
                ExamSpecification.withFilters(
                        keyword,
                        numericId,
                        subject,
                        grade,
                        examType,
                        examCode,
                        schoolYear,
                        status,
                        visibility,
                        ownerId,
                        actor.getId(),
                        canManageAll(actor)
                ),
                pageable
        );

        Map<UUID, Integer> sectionCountByExamId = new LinkedHashMap<>();
        List<UUID> examIds = page.getContent().stream().map(Exam::getId).toList();
        if (!examIds.isEmpty()) {
            for (Object[] row : examSectionRepository.countByExamIdIn(examIds)) {
                if (row != null && row.length >= 2 && row[0] instanceof UUID examId && row[1] instanceof Number count) {
                    sectionCountByExamId.put(examId, count.intValue());
                }
            }
        }

        return PageResponse.from(page, exam -> toSummaryResponse(
                exam,
                sectionCountByExamId.getOrDefault(exam.getId(), 0)
        ));
    }

    @Override
    public ExamDetailResponse getExamById(UUID id, boolean resolveMediaUrls, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(id);
        assertCanRead(exam, actor);
        return buildDetailResponse(exam, resolveMediaUrls);
    }

    @Override
    public ExamDetailResponse getExamByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor) {
        Exam exam = examRepository.findByNumericIdAndStatusNot(numericId, ExamStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.EXAM_NOT_FOUND,
                        "Exam not found with numericId: " + numericId
                ));
        assertCanRead(exam, actor);
        return buildDetailResponse(exam, resolveMediaUrls);
    }

    @Override
    public ExamFullResponse getExamFull(UUID id, boolean resolveMediaUrls, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(id);
        assertCanRead(exam, actor);
        return buildFullResponse(exam, resolveMediaUrls);
    }

    @Override
    @Transactional
    public ExamDetailResponse updateExam(UUID id, UpdateExamRequest request, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(id);
        assertCanModify(exam, actor);

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> instructions = request.instructions() == null || request.instructions().isEmpty()
                ? null
                : contentBlockService.normalizeAndCollectMedia(request.instructions(), false, "instructions", mediaCollector);
        List<ContentBlock> closing = request.closing() == null || request.closing().isEmpty()
                ? null
                : contentBlockService.normalizeAndCollectMedia(request.closing(), false, "closing", mediaCollector);

        if (request.sourceFileId() != null) {
            mediaCollector.putIfAbsent(request.sourceFileId(), "");
        }
        contentBlockService.validateCollectedMedia(mediaCollector, actor);

        exam.setTitle(request.title().trim());
        exam.setSubject(trimToNull(request.subject()));
        exam.setGrade(trimToNull(request.grade()));
        exam.setExamType(trimToNull(request.examType()));
        exam.setExamCode(trimToNull(request.examCode()));
        exam.setSchoolYear(trimToNull(request.schoolYear()));
        exam.setOrganization(trimToNull(request.organization()));
        if (request.language() != null && !request.language().isBlank()) {
            exam.setLanguage(request.language().trim());
        }
        exam.setDurationMinutes(request.durationMinutes());
        exam.setTotalPoints(request.totalPoints());
        exam.setInstructions(instructions);
        exam.setClosing(closing);
        exam.setSourceFileId(request.sourceFileId());
        exam.setSourcePages(request.sourcePages());
        if (request.visibility() != null) {
            exam.setVisibility(request.visibility());
        }

        Exam saved = examRepository.save(exam);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public ExamDetailResponse updateExamStatus(UUID id, UpdateExamStatusRequest request, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(id);
        assertCanModify(exam, actor);

        ExamStatus targetStatus = request.status();
        if (targetStatus == ExamStatus.DELETED) {
            throw new AppException(ErrorCode.EXAM_INVALID_STATE, "Use DELETE endpoint to delete an exam");
        }

        recalculateExamStats(exam, false);
        if (targetStatus == ExamStatus.PUBLISHED && exam.getTotalQuestions() <= 0) {
            throw new AppException(
                    ErrorCode.EXAM_INVALID_STATE,
                    "Cannot publish an exam with zero questions"
            );
        }

        exam.setStatus(targetStatus);
        Exam saved = examRepository.save(exam);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public ExamFullResponse cloneExam(UUID id, UserPrincipal actor) {
        Exam source = findNonDeletedOrThrow(id);
        assertCanRead(source, actor);

        Exam cloned = Exam.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM))
                .title(source.getTitle() + " (Copy)")
                .subject(source.getSubject())
                .grade(source.getGrade())
                .examType(source.getExamType())
                .examCode(source.getExamCode())
                .schoolYear(source.getSchoolYear())
                .organization(source.getOrganization())
                .language(source.getLanguage())
                .durationMinutes(source.getDurationMinutes())
                .totalPoints(source.getTotalPoints())
                .totalQuestions(source.getTotalQuestions())
                .instructions(source.getInstructions())
                .closing(source.getClosing())
                .sourceFileId(source.getSourceFileId())
                .sourcePages(source.getSourcePages())
                .sourceMatrixId(source.getSourceMatrixId())
                .hasAnswers(source.isHasAnswers())
                .hasSolutions(source.isHasSolutions())
                .status(ExamStatus.DRAFT)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(actor.getId())
                .build();

        Exam savedClone = examRepository.save(cloned);

        List<ExamSection> sourceSections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(source.getId());
        List<UUID> sourceSectionIds = sourceSections.stream().map(ExamSection::getId).toList();
        Map<UUID, List<ExamSectionItem>> sourceItemsBySection = sourceSectionIds.isEmpty()
                ? Map.of()
                : examSectionItemRepository.findBySectionIdInOrderBySectionIdAscOrderIndexAsc(sourceSectionIds)
                        .stream()
                        .collect(Collectors.groupingBy(ExamSectionItem::getSectionId));

        for (ExamSection sourceSection : sourceSections) {
            ExamSection clonedSection = examSectionRepository.save(ExamSection.builder()
                    .examId(savedClone.getId())
                    .orderIndex(sourceSection.getOrderIndex())
                    .label(sourceSection.getLabel())
                    .title(sourceSection.getTitle())
                    .introduction(sourceSection.getIntroduction())
                    .points(sourceSection.getPoints())
                    .sourceMeta(sourceSection.getSourceMeta())
                    .build());

            List<ExamSectionItem> sourceItems = sourceItemsBySection.getOrDefault(sourceSection.getId(), List.of());
            List<ExamSectionItem> clonedItems = new ArrayList<>(sourceItems.size());
            for (ExamSectionItem item : sourceItems) {
                clonedItems.add(ExamSectionItem.builder()
                        .sectionId(clonedSection.getId())
                        .orderIndex(item.getOrderIndex())
                        .itemType(item.getItemType())
                        .questionId(item.getQuestionId())
                        .questionGroupId(item.getQuestionGroupId())
                        .displayNumber(item.getDisplayNumber())
                        .displayLabel(item.getDisplayLabel())
                        .pointsOverride(item.getPointsOverride())
                        .build());
            }
            if (!clonedItems.isEmpty()) {
                examSectionItemRepository.saveAll(clonedItems);
            }
        }

        recalculateExamStats(savedClone, false);
        savedClone = examRepository.save(savedClone);
        return buildFullResponse(savedClone, true);
    }

    @Override
    @Transactional
    public void deleteExam(UUID id, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(id);
        assertCanModify(exam, actor);

        for (ExamDeletionHook hook : examDeletionHooks) {
            hook.assertCanDeleteExam(id);
        }

        exam.setStatus(ExamStatus.DELETED);
        exam.setDeletedAt(Instant.now());
        examRepository.save(exam);

        for (ExamDeletionHook hook : examDeletionHooks) {
            hook.onExamDeleted(id);
        }
    }

    @Override
    @Transactional
    public ExamSectionDetailResponse addSection(UUID examId, CreateExamSectionRequest request, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        int nextOrder = examSectionRepository.findByExamIdOrderByOrderIndexAsc(examId).size();
        ExamSection savedSection = createSectionInternal(examId, nextOrder, request, actor);

        recalculateExamStats(exam, false);
        examRepository.save(exam);

        return buildSectionDetailResponse(savedSection, true);
    }

    @Override
    @Transactional
    public ExamSectionDetailResponse updateSection(
            UUID examId,
            UUID sectionId,
            UpdateExamSectionRequest request,
            UserPrincipal actor
    ) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        ExamSection section = findSectionOrThrow(examId, sectionId);
        List<ContentBlock> intro = request.introduction() == null || request.introduction().isEmpty()
                ? null
                : contentBlockService.normalizeAndValidateSingle(request.introduction(), false, "introduction", actor);

        section.setLabel(trimToNull(request.label()));
        section.setTitle(trimToNull(request.title()));
        section.setIntroduction(intro);
        section.setPoints(request.points());
        section.setSourceMeta(request.sourceMeta());

        ExamSection saved = examSectionRepository.save(section);
        return buildSectionDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public ExamDetailResponse reorderSections(
            UUID examId,
            ReorderExamSectionsRequest request,
            UserPrincipal actor
    ) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        List<ExamSection> sections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(examId);
        if (request.sectionIds().size() != sections.size()) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Reorder list must contain all " + sections.size() + " sections of the exam"
            );
        }

        Map<UUID, ExamSection> byId = sections.stream()
                .collect(Collectors.toMap(ExamSection::getId, Function.identity()));
        Set<UUID> seen = new LinkedHashSet<>();

        for (int i = 0; i < request.sectionIds().size(); i++) {
            UUID sectionId = request.sectionIds().get(i);
            if (!seen.add(sectionId)) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Duplicate sectionId '" + sectionId + "'");
            }
            ExamSection section = byId.get(sectionId);
            if (section == null) {
                throw new AppException(ErrorCode.EXAM_SECTION_NOT_FOUND, "Section '" + sectionId + "' does not belong to exam");
            }
            section.setOrderIndex(i);
        }

        examSectionRepository.saveAll(sections);
        return buildDetailResponse(exam, true);
    }

    @Override
    @Transactional
    public void deleteSection(UUID examId, UUID sectionId, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        ExamSection section = findSectionOrThrow(examId, sectionId);
        examSectionItemRepository.deleteBySectionId(sectionId);
        examSectionRepository.delete(section);

        List<ExamSection> remaining = examSectionRepository.findByExamIdOrderByOrderIndexAsc(examId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setOrderIndex(i);
        }
        examSectionRepository.saveAll(remaining);

        recalculateExamStats(exam, false);
        examRepository.save(exam);
    }

    @Override
    @Transactional
    public ExamSectionDetailResponse addItemToSection(
            UUID examId,
            UUID sectionId,
            ExamSectionItemInput input,
            UserPrincipal actor
    ) {
        return addItemsBatchToSection(
                examId,
                sectionId,
                new AddExamSectionItemsBatchRequest(List.of(input)),
                actor
        );
    }

    @Override
    @Transactional
    public ExamSectionDetailResponse addItemsBatchToSection(
            UUID examId,
            UUID sectionId,
            AddExamSectionItemsBatchRequest request,
            UserPrincipal actor
    ) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        ExamSection section = findSectionOrThrow(examId, sectionId);
        appendItemsInternal(sectionId, request.items(), actor);

        recalculateExamStats(exam, false);
        examRepository.save(exam);

        return buildSectionDetailResponse(section, true);
    }

    @Override
    @Transactional
    public ExamSectionDetailResponse reorderSectionItems(
            UUID examId,
            UUID sectionId,
            ReorderExamSectionItemsRequest request,
            UserPrincipal actor
    ) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        ExamSection section = findSectionOrThrow(examId, sectionId);
        List<ExamSectionItem> existingItems = examSectionItemRepository.findBySectionIdOrderByOrderIndexAsc(sectionId);
        if (request.items().size() != existingItems.size()) {
            throw new AppException(
                    ErrorCode.EXAM_INVALID_ITEM,
                    "Reorder list must contain all " + existingItems.size() + " items in the section"
            );
        }

        Map<UUID, ExamSectionItem> byId = existingItems.stream()
                .collect(Collectors.toMap(ExamSectionItem::getId, Function.identity()));
        Set<UUID> seen = new LinkedHashSet<>();

        for (int i = 0; i < request.items().size(); i++) {
            ReorderExamSectionItemsRequest.ItemOrder order = request.items().get(i);
            if (!seen.add(order.itemId())) {
                throw new AppException(ErrorCode.EXAM_INVALID_ITEM, "Duplicate itemId '" + order.itemId() + "'");
            }
            ExamSectionItem item = byId.get(order.itemId());
            if (item == null) {
                throw new AppException(ErrorCode.EXAM_SECTION_ITEM_NOT_FOUND);
            }
            item.setOrderIndex(i);
            item.setDisplayNumber(trimToNull(order.displayNumber()));
            item.setDisplayLabel(trimToNull(order.displayLabel()));
            item.setPointsOverride(order.pointsOverride());
        }

        examSectionItemRepository.saveAll(existingItems);
        recalculateExamStats(exam, false);
        examRepository.save(exam);

        return buildSectionDetailResponse(section, true);
    }

    @Override
    @Transactional
    public void removeItemFromSection(UUID examId, UUID sectionId, UUID itemId, UserPrincipal actor) {
        Exam exam = findNonDeletedOrThrow(examId);
        assertCanModify(exam, actor);

        findSectionOrThrow(examId, sectionId);
        ExamSectionItem item = examSectionItemRepository.findByIdAndSectionId(itemId, sectionId)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_SECTION_ITEM_NOT_FOUND));

        examSectionItemRepository.delete(item);

        List<ExamSectionItem> remaining = examSectionItemRepository.findBySectionIdOrderByOrderIndexAsc(sectionId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setOrderIndex(i);
        }
        examSectionItemRepository.saveAll(remaining);

        recalculateExamStats(exam, false);
        examRepository.save(exam);
    }

    private ExamSection createSectionInternal(
            UUID examId,
            int orderIndex,
            CreateExamSectionRequest request,
            UserPrincipal actor
    ) {
        List<ContentBlock> intro = request.introduction() == null || request.introduction().isEmpty()
                ? null
                : contentBlockService.normalizeAndValidateSingle(request.introduction(), false, "introduction", actor);

        ExamSection section = ExamSection.builder()
                .examId(examId)
                .orderIndex(orderIndex)
                .label(trimToNull(request.label()))
                .title(trimToNull(request.title()))
                .introduction(intro)
                .points(request.points())
                .sourceMeta(request.sourceMeta())
                .build();

        ExamSection saved = examSectionRepository.save(section);

        if (request.items() != null && !request.items().isEmpty()) {
            appendItemsInternal(saved.getId(), request.items(), actor);
        }

        return saved;
    }

    private void appendItemsInternal(
            UUID sectionId,
            List<ExamSectionItemInput> inputs,
            UserPrincipal actor
    ) {
        int nextOrder = examSectionItemRepository.findBySectionIdOrderByOrderIndexAsc(sectionId).size();
        List<ExamSectionItem> toSave = new ArrayList<>(inputs.size());

        for (ExamSectionItemInput input : inputs) {
            ExamSectionItem.ExamSectionItemBuilder builder = ExamSectionItem.builder()
                    .sectionId(sectionId)
                    .orderIndex(nextOrder++)
                    .displayNumber(trimToNull(input.displayNumber()))
                    .displayLabel(trimToNull(input.displayLabel()))
                    .pointsOverride(input.pointsOverride());

            switch (input.mode()) {
                case EXISTING_QUESTION -> {
                    if (input.questionId() == null) {
                        throw new AppException(
                                ErrorCode.EXAM_INVALID_ITEM,
                                "questionId is required when mode is EXISTING_QUESTION"
                        );
                    }
                    Question question = questionService.getAccessibleQuestionEntity(input.questionId(), actor);
                    builder.itemType(ExamSectionItemType.QUESTION).questionId(question.getId());
                }
                case NEW_QUESTION -> {
                    if (input.newQuestion() == null) {
                        throw new AppException(
                                ErrorCode.EXAM_INVALID_ITEM,
                                "newQuestion is required when mode is NEW_QUESTION"
                        );
                    }
                    Question created = questionService.createQuestionEntity(input.newQuestion(), actor);
                    builder.itemType(ExamSectionItemType.QUESTION).questionId(created.getId());
                }
                case EXISTING_QUESTION_GROUP -> {
                    if (input.questionGroupId() == null) {
                        throw new AppException(
                                ErrorCode.EXAM_INVALID_ITEM,
                                "questionGroupId is required when mode is EXISTING_QUESTION_GROUP"
                        );
                    }
                    QuestionGroup group = questionGroupService.getAccessibleQuestionGroupEntity(
                            input.questionGroupId(), actor
                    );
                    builder.itemType(ExamSectionItemType.QUESTION_GROUP).questionGroupId(group.getId());
                }
                case NEW_QUESTION_GROUP -> {
                    if (input.newQuestionGroup() == null) {
                        throw new AppException(
                                ErrorCode.EXAM_INVALID_ITEM,
                                "newQuestionGroup is required when mode is NEW_QUESTION_GROUP"
                        );
                    }
                    QuestionGroup createdGroup = questionGroupService.createQuestionGroupEntity(
                            input.newQuestionGroup(), actor
                    );
                    builder.itemType(ExamSectionItemType.QUESTION_GROUP).questionGroupId(createdGroup.getId());
                }
            }

            toSave.add(builder.build());
        }

        examSectionItemRepository.saveAll(toSave);
    }

    private void recalculateExamStats(Exam exam, boolean overwriteTotalPointsIfAuto) {
        List<ExamSection> sections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(exam.getId());
        if (sections.isEmpty()) {
            exam.setTotalQuestions(0);
            exam.setHasAnswers(false);
            exam.setHasSolutions(false);
            return;
        }

        List<UUID> sectionIds = sections.stream().map(ExamSection::getId).toList();
        List<ExamSectionItem> allItems = examSectionItemRepository
                .findBySectionIdInOrderBySectionIdAscOrderIndexAsc(sectionIds);

        Set<UUID> directQuestionIds = new LinkedHashSet<>();
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (ExamSectionItem item : allItems) {
            if (item.getItemType() == ExamSectionItemType.QUESTION && item.getQuestionId() != null) {
                directQuestionIds.add(item.getQuestionId());
            } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP && item.getQuestionGroupId() != null) {
                groupIds.add(item.getQuestionGroupId());
            }
        }

        Map<UUID, QuestionGroup> groupsById = groupIds.isEmpty()
                ? Map.of()
                : questionGroupRepository.findAllByIdInAndStatusNot(groupIds, QuestionGroupStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, Function.identity()));

        Map<UUID, List<QuestionGroupItem>> groupItemsByGroupId = groupIds.isEmpty()
                ? Map.of()
                : questionGroupItemRepository.findByGroupIdInOrderByGroupIdAscOrderIndexAsc(groupIds)
                        .stream()
                        .collect(Collectors.groupingBy(QuestionGroupItem::getGroupId));

        Set<UUID> allQuestionIds = new LinkedHashSet<>(directQuestionIds);
        groupItemsByGroupId.values().forEach(list -> list.forEach(gi -> allQuestionIds.add(gi.getQuestionId())));

        Map<UUID, Question> questionsById = allQuestionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(allQuestionIds, QuestionStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity()));

        int totalQuestions = 0;
        boolean hasAnswers = false;
        boolean hasSolutions = false;
        BigDecimal computedPoints = BigDecimal.ZERO;
        boolean hasAnyPoints = false;

        for (ExamSectionItem item : allItems) {
            if (item.getItemType() == ExamSectionItemType.QUESTION) {
                Question q = questionsById.get(item.getQuestionId());
                if (q == null) {
                    continue;
                }
                totalQuestions++;
                if (q.getAnswer() != null) {
                    hasAnswers = true;
                }
                if (q.getSolution() != null && !q.getSolution().isEmpty()) {
                    hasSolutions = true;
                }
                BigDecimal pts = item.getPointsOverride() != null ? item.getPointsOverride() : q.getDefaultPoints();
                if (pts != null) {
                    computedPoints = computedPoints.add(pts);
                    hasAnyPoints = true;
                }
            } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP) {
                QuestionGroup group = groupsById.get(item.getQuestionGroupId());
                if (group == null) {
                    continue;
                }
                List<QuestionGroupItem> gItems = groupItemsByGroupId.getOrDefault(group.getId(), List.of());
                BigDecimal groupChildrenPoints = BigDecimal.ZERO;
                boolean hasChildPoints = false;
                for (QuestionGroupItem gi : gItems) {
                    Question q = questionsById.get(gi.getQuestionId());
                    if (q == null) {
                        continue;
                    }
                    totalQuestions++;
                    if (q.getAnswer() != null) {
                        hasAnswers = true;
                    }
                    if (q.getSolution() != null && !q.getSolution().isEmpty()) {
                        hasSolutions = true;
                    }
                    BigDecimal childPts = gi.getPointsOverride() != null ? gi.getPointsOverride() : q.getDefaultPoints();
                    if (childPts != null) {
                        groupChildrenPoints = groupChildrenPoints.add(childPts);
                        hasChildPoints = true;
                    }
                }
                BigDecimal groupPts = item.getPointsOverride() != null
                        ? item.getPointsOverride()
                        : (group.getDefaultPoints() != null ? group.getDefaultPoints() : (hasChildPoints ? groupChildrenPoints : null));
                if (groupPts != null) {
                    computedPoints = computedPoints.add(groupPts);
                    hasAnyPoints = true;
                }
            }
        }

        exam.setTotalQuestions(totalQuestions);
        exam.setHasAnswers(hasAnswers);
        exam.setHasSolutions(hasSolutions);
        if (hasAnyPoints && (overwriteTotalPointsIfAuto || exam.getTotalPoints() == null)) {
            exam.setTotalPoints(computedPoints);
        }
    }

    private ExamDetailResponse buildDetailResponse(Exam exam, boolean resolveMediaUrls) {
        List<ExamSection> sections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(exam.getId());
        List<UUID> sectionIds = sections.stream().map(ExamSection::getId).toList();
        Map<UUID, Long> itemCounts = sectionIds.isEmpty()
                ? Map.of()
                : examSectionItemRepository.findBySectionIdInOrderBySectionIdAscOrderIndexAsc(sectionIds)
                        .stream()
                        .collect(Collectors.groupingBy(ExamSectionItem::getSectionId, Collectors.counting()));

        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            contentBlockService.collectFileIds(exam.getInstructions(), fileIds);
            contentBlockService.collectFileIds(exam.getClosing(), fileIds);
            sections.forEach(s -> contentBlockService.collectFileIds(s.getIntroduction(), fileIds));
            resolvedUrls = contentBlockService.resolveUrls(fileIds);
        }

        Map<UUID, String> finalUrls = resolvedUrls;
        List<ExamSectionSummaryResponse> sectionSummaries = sections.stream()
                .map(s -> new ExamSectionSummaryResponse(
                        s.getId(),
                        s.getOrderIndex(),
                        s.getLabel(),
                        s.getTitle(),
                        contentBlockService.enrichMediaUrls(s.getIntroduction(), finalUrls),
                        s.getPoints(),
                        itemCounts.getOrDefault(s.getId(), 0L).intValue(),
                        s.getSourceMeta()
                ))
                .toList();

        return new ExamDetailResponse(
                exam.getId(),
                exam.getNumericId(),
                exam.getTitle(),
                exam.getSubject(),
                exam.getGrade(),
                exam.getExamType(),
                exam.getExamCode(),
                exam.getSchoolYear(),
                exam.getOrganization(),
                exam.getLanguage(),
                exam.getDurationMinutes(),
                exam.getTotalPoints(),
                exam.getTotalQuestions(),
                contentBlockService.enrichMediaUrls(exam.getInstructions(), finalUrls),
                contentBlockService.enrichMediaUrls(exam.getClosing(), finalUrls),
                exam.getSourceFileId(),
                exam.getSourcePages(),
                exam.getSourceMatrixId(),
                exam.isHasAnswers(),
                exam.isHasSolutions(),
                exam.getStatus(),
                exam.getVisibility(),
                exam.getOwnerId(),
                exam.getVersion(),
                sectionSummaries,
                exam.getCreatedAt(),
                exam.getUpdatedAt()
        );
    }

    private ExamFullResponse buildFullResponse(Exam exam, boolean resolveMediaUrls) {
        List<ExamSection> sections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(exam.getId());
        List<UUID> sectionIds = sections.stream().map(ExamSection::getId).toList();
        List<ExamSectionItem> allItems = sectionIds.isEmpty()
                ? List.of()
                : examSectionItemRepository.findBySectionIdInOrderBySectionIdAscOrderIndexAsc(sectionIds);

        LoadedSectionGraph graph = loadGraph(sections, allItems, exam, resolveMediaUrls);
        List<ExamSectionDetailResponse> sectionResponses = buildSectionResponses(sections, graph);

        return new ExamFullResponse(
                exam.getId(),
                exam.getNumericId(),
                exam.getTitle(),
                exam.getSubject(),
                exam.getGrade(),
                exam.getExamType(),
                exam.getExamCode(),
                exam.getSchoolYear(),
                exam.getOrganization(),
                exam.getLanguage(),
                exam.getDurationMinutes(),
                exam.getTotalPoints(),
                exam.getTotalQuestions(),
                contentBlockService.enrichMediaUrls(exam.getInstructions(), graph.resolvedUrls()),
                contentBlockService.enrichMediaUrls(exam.getClosing(), graph.resolvedUrls()),
                exam.getSourceFileId(),
                exam.getSourcePages(),
                exam.getSourceMatrixId(),
                exam.isHasAnswers(),
                exam.isHasSolutions(),
                exam.getStatus(),
                exam.getVisibility(),
                exam.getOwnerId(),
                exam.getVersion(),
                sectionResponses,
                exam.getCreatedAt(),
                exam.getUpdatedAt()
        );
    }

    private ExamSectionDetailResponse buildSectionDetailResponse(ExamSection section, boolean resolveMediaUrls) {
        List<ExamSection> singleList = List.of(section);
        List<ExamSectionItem> items = examSectionItemRepository.findBySectionIdOrderByOrderIndexAsc(section.getId());
        LoadedSectionGraph graph = loadGraph(singleList, items, null, resolveMediaUrls);
        return buildSectionResponses(singleList, graph).getFirst();
    }

    private record LoadedSectionGraph(
            Map<UUID, List<ExamSectionItem>> itemsBySectionId,
            Map<UUID, QuestionGroup> groupsById,
            Map<UUID, List<QuestionGroupItem>> groupItemsByGroupId,
            Map<UUID, Question> questionsById,
            Map<UUID, String> resolvedUrls,
            Map<UUID, TopicBriefResponse> topicsById
    ) {
    }

    private LoadedSectionGraph loadGraph(
            List<ExamSection> sections,
            List<ExamSectionItem> allItems,
            Exam examOrNull,
            boolean resolveMediaUrls
    ) {
        Map<UUID, List<ExamSectionItem>> itemsBySectionId = allItems.stream()
                .collect(Collectors.groupingBy(ExamSectionItem::getSectionId));

        Set<UUID> groupIds = new LinkedHashSet<>();
        Set<UUID> questionIds = new LinkedHashSet<>();
        for (ExamSectionItem item : allItems) {
            if (item.getItemType() == ExamSectionItemType.QUESTION && item.getQuestionId() != null) {
                questionIds.add(item.getQuestionId());
            } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP && item.getQuestionGroupId() != null) {
                groupIds.add(item.getQuestionGroupId());
            }
        }

        Map<UUID, QuestionGroup> groupsById = groupIds.isEmpty()
                ? Map.of()
                : questionGroupRepository.findAllByIdInAndStatusNot(groupIds, QuestionGroupStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, Function.identity()));

        Map<UUID, List<QuestionGroupItem>> groupItemsByGroupId = groupIds.isEmpty()
                ? Map.of()
                : questionGroupItemRepository.findByGroupIdInOrderByGroupIdAscOrderIndexAsc(groupIds)
                        .stream()
                        .collect(Collectors.groupingBy(QuestionGroupItem::getGroupId));

        groupItemsByGroupId.values().forEach(list -> list.forEach(gi -> questionIds.add(gi.getQuestionId())));

        Map<UUID, Question> questionsById = questionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(questionIds, QuestionStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity()));

        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            if (examOrNull != null) {
                contentBlockService.collectFileIds(examOrNull.getInstructions(), fileIds);
                contentBlockService.collectFileIds(examOrNull.getClosing(), fileIds);
            }
            sections.forEach(s -> contentBlockService.collectFileIds(s.getIntroduction(), fileIds));
            groupsById.values().forEach(g -> contentBlockService.collectFileIds(g.getIntroduction(), fileIds));
            questionsById.values().forEach(q -> questionMapper.collectMediaFileIds(q, fileIds));
            resolvedUrls = contentBlockService.resolveUrls(fileIds);
        }

        Set<UUID> topicIds = new LinkedHashSet<>();
        groupsById.values().forEach(g -> {
            if (g.getTopicId() != null) {
                topicIds.add(g.getTopicId());
            }
        });
        questionsById.values().forEach(q -> {
            if (q.getTopicId() != null) {
                topicIds.add(q.getTopicId());
            }
        });
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        return new LoadedSectionGraph(
                itemsBySectionId,
                groupsById,
                groupItemsByGroupId,
                questionsById,
                resolvedUrls,
                topicsById
        );
    }

    private List<ExamSectionDetailResponse> buildSectionResponses(
            List<ExamSection> sections,
            LoadedSectionGraph graph
    ) {
        List<ExamSectionDetailResponse> result = new ArrayList<>(sections.size());
        for (ExamSection section : sections) {
            List<ExamSectionItem> items = graph.itemsBySectionId().getOrDefault(section.getId(), List.of());
            List<ExamSectionItemDetailResponse> itemResponses = new ArrayList<>(items.size());

            for (ExamSectionItem item : items) {
                if (item.getItemType() == ExamSectionItemType.QUESTION) {
                    Question q = graph.questionsById().get(item.getQuestionId());
                    if (q == null) {
                        continue;
                    }
                    itemResponses.add(new ExamSectionItemDetailResponse(
                            item.getId(),
                            item.getOrderIndex(),
                            item.getItemType(),
                            item.getDisplayNumber(),
                            item.getDisplayLabel(),
                            item.getPointsOverride(),
                            questionMapper.toResponse(q, graph.resolvedUrls(), graph.topicsById()),
                            null
                    ));
                } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP) {
                    QuestionGroup group = graph.groupsById().get(item.getQuestionGroupId());
                    if (group == null) {
                        continue;
                    }
                    List<QuestionGroupItem> gItems = graph.groupItemsByGroupId()
                            .getOrDefault(group.getId(), List.of());
                    List<QuestionGroupItemResponse> childResponses = new ArrayList<>(gItems.size());
                    for (QuestionGroupItem gi : gItems) {
                        Question childQ = graph.questionsById().get(gi.getQuestionId());
                        if (childQ == null) {
                            continue;
                        }
                        childResponses.add(new QuestionGroupItemResponse(
                                gi.getId(),
                                gi.getOrderIndex(),
                                gi.getPointsOverride(),
                                questionMapper.toResponse(childQ, graph.resolvedUrls(), graph.topicsById())
                        ));
                    }
                    QuestionGroupResponse groupResponse = new QuestionGroupResponse(
                            group.getId(),
                            group.getNumericId(),
                            group.getLabel(),
                            group.getTitle(),
                            contentBlockService.enrichMediaUrls(group.getIntroduction(), graph.resolvedUrls()),
                            group.getDefaultPoints(),
                            group.getSubject(),
                            group.getGrade(),
                            group.getTopicId() != null ? graph.topicsById().get(group.getTopicId()) : null,
                            group.getTags() != null ? group.getTags() : List.of(),
                            group.getStatus(),
                            group.getVisibility(),
                            group.getOwnerId(),
                            group.getSourceMeta(),
                            group.getVersion(),
                            childResponses,
                            group.getCreatedAt(),
                            group.getUpdatedAt()
                    );
                    itemResponses.add(new ExamSectionItemDetailResponse(
                            item.getId(),
                            item.getOrderIndex(),
                            item.getItemType(),
                            item.getDisplayNumber(),
                            item.getDisplayLabel(),
                            item.getPointsOverride(),
                            null,
                            groupResponse
                    ));
                }
            }

            result.add(new ExamSectionDetailResponse(
                    section.getId(),
                    section.getOrderIndex(),
                    section.getLabel(),
                    section.getTitle(),
                    contentBlockService.enrichMediaUrls(section.getIntroduction(), graph.resolvedUrls()),
                    section.getPoints(),
                    section.getSourceMeta(),
                    itemResponses
            ));
        }
        return result;
    }

    private ExamSummaryResponse toSummaryResponse(Exam exam, int sectionCount) {
        return new ExamSummaryResponse(
                exam.getId(),
                exam.getNumericId(),
                exam.getTitle(),
                exam.getSubject(),
                exam.getGrade(),
                exam.getExamType(),
                exam.getExamCode(),
                exam.getSchoolYear(),
                exam.getOrganization(),
                exam.getLanguage(),
                exam.getDurationMinutes(),
                exam.getTotalPoints(),
                exam.getTotalQuestions(),
                sectionCount,
                exam.isHasAnswers(),
                exam.isHasSolutions(),
                exam.getStatus(),
                exam.getVisibility(),
                exam.getOwnerId(),
                exam.getCreatedAt(),
                exam.getUpdatedAt()
        );
    }

    private Exam findNonDeletedOrThrow(UUID id) {
        return examRepository.findByIdAndStatusNot(id, ExamStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_NOT_FOUND));
    }

    private ExamSection findSectionOrThrow(UUID examId, UUID sectionId) {
        return examSectionRepository.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_SECTION_NOT_FOUND));
    }

    private void assertCanRead(Exam exam, UserPrincipal actor) {
        if (canManageAll(actor)
                || exam.getOwnerId().equals(actor.getId())
                || (exam.getVisibility() == ContentVisibility.PUBLIC && exam.getStatus() == ExamStatus.PUBLISHED)) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this exam");
    }

    private void assertCanModify(Exam exam, UserPrincipal actor) {
        if (canManageAll(actor) || exam.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to modify this exam");
    }

    private boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

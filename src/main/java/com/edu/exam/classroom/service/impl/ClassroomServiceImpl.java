package com.edu.exam.classroom.service.impl;

import com.edu.exam.classroom.dto.AddClassroomMemberRequest;
import com.edu.exam.classroom.dto.ClassroomDetailResponse;
import com.edu.exam.classroom.dto.ClassroomMemberResponse;
import com.edu.exam.classroom.dto.ClassroomSummaryResponse;
import com.edu.exam.classroom.dto.CreateClassroomRequest;
import com.edu.exam.classroom.dto.JoinClassroomRequest;
import com.edu.exam.classroom.dto.JoinCodeResponse;
import com.edu.exam.classroom.dto.UpdateClassroomMemberRequest;
import com.edu.exam.classroom.dto.UpdateClassroomRequest;
import com.edu.exam.classroom.dto.UpdateClassroomStatusRequest;
import com.edu.exam.classroom.entity.Classroom;
import com.edu.exam.classroom.entity.ClassroomMember;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import com.edu.exam.classroom.entity.ClassroomStatus;
import com.edu.exam.classroom.repository.ClassroomMemberRepository;
import com.edu.exam.classroom.repository.ClassroomMemberRepository.ClassroomMemberCountProjection;
import com.edu.exam.classroom.repository.ClassroomRepository;
import com.edu.exam.classroom.repository.ClassroomSpecification;
import com.edu.exam.classroom.service.ClassroomDeletionHook;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.classroom.service.ClassroomService;
import com.edu.exam.classroom.service.JoinCodeGenerator;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ quản lý lớp học, thành viên lớp học và {@link ClassroomMembershipProvider}.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClassroomServiceImpl implements ClassroomService, ClassroomMembershipProvider {

    private static final Set<ClassroomMemberStatus> LIVE_MEMBER_STATUSES =
            EnumSet.of(ClassroomMemberStatus.PENDING, ClassroomMemberStatus.ACTIVE);
    private static final Set<ClassroomMemberRole> TEACHER_ROLES =
            EnumSet.of(ClassroomMemberRole.OWNER, ClassroomMemberRole.CO_TEACHER);

    private final ClassroomRepository classroomRepository;
    private final ClassroomMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final NumericIdGenerator numericIdGenerator;
    private final JoinCodeGenerator joinCodeGenerator;
    private final List<ClassroomDeletionHook> deletionHooks;

    @Override
    @Transactional
    public ClassroomDetailResponse createClassroom(CreateClassroomRequest request, UserPrincipal actor) {
        if (request.coverFileId() != null) {
            fileStorageService.validateAccessibleMediaFiles(Map.of(request.coverFileId(), "image/"), actor);
        }

        boolean joinCodeEnabled = request.joinCodeEnabled() == null || request.joinCodeEnabled();
        boolean approvalRequired = request.approvalRequired() == null || request.approvalRequired();
        String joinCode = joinCodeGenerator.generateUnique(
                code -> classroomRepository.existsByJoinCodeIgnoreCaseAndStatusNot(code, ClassroomStatus.DELETED)
        );

        Classroom classroom = Classroom.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.CLASSROOM))
                .name(request.name().trim())
                .code(trimToNull(request.code()))
                .subject(trimToNull(request.subject()))
                .grade(trimToNull(request.grade()))
                .schoolYear(trimToNull(request.schoolYear()))
                .description(trimToNull(request.description()))
                .coverFileId(request.coverFileId())
                .joinCode(joinCode)
                .joinCodeEnabled(joinCodeEnabled)
                .approvalRequired(approvalRequired)
                .maxStudents(request.maxStudents())
                .status(ClassroomStatus.ACTIVE)
                .ownerId(actor.getId())
                .build();

        Classroom saved = classroomRepository.save(classroom);

        ClassroomMember ownerMember = ClassroomMember.builder()
                .classroomId(saved.getId())
                .userId(actor.getId())
                .memberRole(ClassroomMemberRole.OWNER)
                .status(ClassroomMemberStatus.ACTIVE)
                .joinedAt(Instant.now())
                .approvedBy(actor.getId())
                .build();
        memberRepository.save(ownerMember);

        return buildDetailResponse(saved, ClassroomMemberRole.OWNER, actor);
    }

    @Override
    public PageResponse<ClassroomSummaryResponse> searchClassrooms(
            String keyword,
            String subject,
            String grade,
            String schoolYear,
            ClassroomStatus status,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Collection<UUID> restrictToIds = null;
        if (!isAdmin(actor)) {
            restrictToIds = findActiveClassroomIdsByUser(actor.getId());
        }

        Specification<Classroom> spec = ClassroomSpecification.filter(
                keyword, subject, grade, schoolYear, status, ownerId, restrictToIds
        );
        Page<Classroom> page = classroomRepository.findAll(spec, pageable);
        List<Classroom> classrooms = page.getContent();
        if (classrooms.isEmpty()) {
            return PageResponse.from(page.map(c -> null));
        }

        List<UUID> classroomIds = classrooms.stream().map(Classroom::getId).toList();
        Map<UUID, MemberCounts> countsByClassroomId = loadMemberCounts(classroomIds);
        Map<UUID, ClassroomMemberRole> myRolesByClassroomId = memberRepository
                .findByClassroomIdInAndUserIdAndStatus(classroomIds, actor.getId(), ClassroomMemberStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(ClassroomMember::getClassroomId, ClassroomMember::getMemberRole, (a, b) -> a));

        Set<UUID> coverIds = classrooms.stream()
                .map(Classroom::getCoverFileId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, String> coverUrls = coverIds.isEmpty()
                ? Map.of()
                : fileStorageService.resolvePresignedUrls(coverIds, null);

        Page<ClassroomSummaryResponse> mapped = page.map(c -> {
            MemberCounts counts = countsByClassroomId.getOrDefault(c.getId(), MemberCounts.EMPTY);
            ClassroomMemberRole myRole = myRolesByClassroomId.get(c.getId());
            boolean showPending = isAdmin(actor) || isTeacherRole(myRole);
            return new ClassroomSummaryResponse(
                    c.getId(),
                    c.getNumericId(),
                    c.getName(),
                    c.getCode(),
                    c.getSubject(),
                    c.getGrade(),
                    c.getSchoolYear(),
                    c.getCoverFileId(),
                    c.getCoverFileId() != null ? coverUrls.get(c.getCoverFileId()) : null,
                    c.isJoinCodeEnabled(),
                    c.isApprovalRequired(),
                    c.getMaxStudents(),
                    c.getStatus(),
                    c.getOwnerId(),
                    myRole,
                    counts.studentCount(),
                    counts.teacherCount(),
                    showPending ? counts.pendingCount() : 0L,
                    c.getCreatedAt(),
                    c.getUpdatedAt()
            );
        });
        return PageResponse.from(mapped);
    }

    @Override
    public ClassroomDetailResponse getClassroomById(UUID id, UserPrincipal actor) {
        Classroom classroom = findNonDeletedOrThrow(id);
        ClassroomMemberRole myRole = assertCanRead(classroom, actor);
        return buildDetailResponse(classroom, myRole, actor);
    }

    @Override
    public ClassroomDetailResponse getClassroomByNumericId(Long numericId, UserPrincipal actor) {
        Classroom classroom = classroomRepository.findByNumericIdAndStatusNot(numericId, ClassroomStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_NOT_FOUND));
        ClassroomMemberRole myRole = assertCanRead(classroom, actor);
        return buildDetailResponse(classroom, myRole, actor);
    }

    @Override
    @Transactional
    public ClassroomDetailResponse updateClassroom(UUID id, UpdateClassroomRequest request, UserPrincipal actor) {
        Classroom classroom = findNonDeletedOrThrow(id);
        ClassroomMemberRole myRole = assertCanManageClassroom(classroom, actor);

        if (request.coverFileId() != null && !Objects.equals(request.coverFileId(), classroom.getCoverFileId())) {
            fileStorageService.validateAccessibleMediaFiles(Map.of(request.coverFileId(), "image/"), actor);
        }

        if (request.maxStudents() != null) {
            long currentStudents = memberRepository.countByClassroomIdAndMemberRoleAndStatus(
                    classroom.getId(), ClassroomMemberRole.STUDENT, ClassroomMemberStatus.ACTIVE
            );
            if (request.maxStudents() < currentStudents) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "maxStudents (" + request.maxStudents() + ") cannot be less than current active student count (" + currentStudents + ")"
                );
            }
        }

        classroom.setName(request.name().trim());
        classroom.setCode(trimToNull(request.code()));
        classroom.setSubject(trimToNull(request.subject()));
        classroom.setGrade(trimToNull(request.grade()));
        classroom.setSchoolYear(trimToNull(request.schoolYear()));
        classroom.setDescription(trimToNull(request.description()));
        classroom.setCoverFileId(request.coverFileId());
        if (request.joinCodeEnabled() != null) {
            classroom.setJoinCodeEnabled(request.joinCodeEnabled());
        }
        if (request.approvalRequired() != null) {
            classroom.setApprovalRequired(request.approvalRequired());
        }
        classroom.setMaxStudents(request.maxStudents());

        Classroom saved = classroomRepository.save(classroom);
        return buildDetailResponse(saved, myRole, actor);
    }

    @Override
    @Transactional
    public ClassroomDetailResponse updateClassroomStatus(
            UUID id,
            UpdateClassroomStatusRequest request,
            UserPrincipal actor
    ) {
        Classroom classroom = findNonDeletedOrThrow(id);
        assertOwnerOrAdmin(classroom, actor);

        ClassroomStatus target = request.status();
        if (target == ClassroomStatus.DELETED) {
            throw new AppException(ErrorCode.CLASSROOM_INVALID_STATE, "Use DELETE endpoint to delete a classroom");
        }

        classroom.setStatus(target);
        Classroom saved = classroomRepository.save(classroom);
        ClassroomMemberRole myRole = findActiveRole(saved.getId(), actor.getId());
        return buildDetailResponse(saved, myRole, actor);
    }

    @Override
    @Transactional
    public JoinCodeResponse rotateJoinCode(UUID id, UserPrincipal actor) {
        Classroom classroom = findNonDeletedOrThrow(id);
        assertCanManageClassroom(classroom, actor);
        assertActiveStatus(classroom);

        String newCode = joinCodeGenerator.generateUnique(
                code -> classroomRepository.existsByJoinCodeIgnoreCaseAndStatusNot(code, ClassroomStatus.DELETED)
        );
        classroom.setJoinCode(newCode);
        Classroom saved = classroomRepository.save(classroom);
        return new JoinCodeResponse(saved.getId(), saved.getJoinCode(), saved.isJoinCodeEnabled());
    }

    @Override
    @Transactional
    public ClassroomMemberResponse joinClassroom(JoinClassroomRequest request, UserPrincipal actor) {
        String normalizedCode = request.joinCode().trim().toUpperCase(Locale.ROOT);
        Classroom classroom = classroomRepository.findByJoinCodeIgnoreCaseAndStatusNot(
                        normalizedCode, ClassroomStatus.DELETED
                )
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_JOIN_CODE_INVALID));

        if (classroom.getStatus() != ClassroomStatus.ACTIVE || !classroom.isJoinCodeEnabled()) {
            throw new AppException(ErrorCode.CLASSROOM_JOIN_CODE_INVALID, "Classroom join code is currently disabled");
        }

        boolean alreadyLive = memberRepository.existsByClassroomIdAndUserIdAndStatusIn(
                classroom.getId(), actor.getId(), LIVE_MEMBER_STATUSES
        );
        if (alreadyLive) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_ALREADY_EXISTS);
        }

        ClassroomMemberStatus initialStatus = classroom.isApprovalRequired()
                ? ClassroomMemberStatus.PENDING
                : ClassroomMemberStatus.ACTIVE;

        if (initialStatus == ClassroomMemberStatus.ACTIVE) {
            assertHasStudentCapacity(classroom);
        }

        Instant now = Instant.now();
        ClassroomMember member = ClassroomMember.builder()
                .classroomId(classroom.getId())
                .userId(actor.getId())
                .memberRole(ClassroomMemberRole.STUDENT)
                .status(initialStatus)
                .joinedAt(initialStatus == ClassroomMemberStatus.ACTIVE ? now : null)
                .build();
        ClassroomMember saved = memberRepository.save(member);
        User user = userRepository.findById(actor.getId()).orElse(null);
        return toMemberResponse(saved, user);
    }

    @Override
    public PageResponse<ClassroomMemberResponse> listMembers(
            UUID classroomId,
            String keyword,
            ClassroomMemberRole memberRole,
            ClassroomMemberStatus status,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Classroom classroom = findNonDeletedOrThrow(classroomId);
        ClassroomMemberRole myRole = assertCanRead(classroom, actor);
        boolean canManage = isAdmin(actor) || isTeacherRole(myRole);

        ClassroomMemberStatus effectiveStatus = canManage ? status : ClassroomMemberStatus.ACTIVE;

        boolean filterUserIds = false;
        Set<UUID> matchedUserIds = Set.of();
        if (keyword != null && !keyword.isBlank()) {
            String normalizedKw = keyword.trim().toLowerCase(Locale.ROOT);
            matchedUserIds = userRepository.findAll((root, query, cb) -> {
                String pattern = "%" + escapeLike(normalizedKw) + "%";
                return cb.or(
                        cb.like(cb.lower(root.get("username")), pattern, '\\'),
                        cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("email")), pattern, '\\')
                );
            }).stream().map(User::getId).collect(Collectors.toSet());
            filterUserIds = true;
            if (matchedUserIds.isEmpty()) {
                return PageResponse.from(Page.empty(pageable));
            }
        }

        Page<ClassroomMember> page = memberRepository.searchMembers(
                classroomId,
                memberRole,
                effectiveStatus,
                filterUserIds,
                matchedUserIds.isEmpty() ? List.of(UUID.randomUUID()) : matchedUserIds,
                pageable
        );

        Set<UUID> userIds = page.getContent().stream()
                .map(ClassroomMember::getUserId)
                .collect(Collectors.toSet());
        Map<UUID, User> usersById = userIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(userIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));

        return PageResponse.from(page.map(m -> toMemberResponse(m, usersById.get(m.getUserId()))));
    }

    @Override
    @Transactional
    public ClassroomMemberResponse addMember(
            UUID classroomId,
            AddClassroomMemberRequest request,
            UserPrincipal actor
    ) {
        Classroom classroom = findNonDeletedOrThrow(classroomId);
        assertCanManageClassroom(classroom, actor);
        assertActiveStatus(classroom);

        if (request.memberRole() == ClassroomMemberRole.OWNER) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_INVALID, "Cannot assign OWNER role directly");
        }

        User targetUser = resolveTargetUser(request);

        if (request.memberRole() == ClassroomMemberRole.CO_TEACHER) {
            assertOwnerOrAdmin(classroom, actor);
            if (targetUser.getRole() != UserRole.TEACHER && targetUser.getRole() != UserRole.ADMIN) {
                throw new AppException(
                        ErrorCode.CLASSROOM_MEMBER_INVALID,
                        "Only users with TEACHER or ADMIN role can be added as CO_TEACHER"
                );
            }
        }

        boolean alreadyLive = memberRepository.existsByClassroomIdAndUserIdAndStatusIn(
                classroomId, targetUser.getId(), LIVE_MEMBER_STATUSES
        );
        if (alreadyLive) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_ALREADY_EXISTS);
        }

        if (request.memberRole() == ClassroomMemberRole.STUDENT) {
            assertHasStudentCapacity(classroom);
        }

        ClassroomMember member = ClassroomMember.builder()
                .classroomId(classroomId)
                .userId(targetUser.getId())
                .memberRole(request.memberRole())
                .status(ClassroomMemberStatus.ACTIVE)
                .joinedAt(Instant.now())
                .approvedBy(actor.getId())
                .build();
        return toMemberResponse(memberRepository.save(member), targetUser);
    }

    @Override
    @Transactional
    public ClassroomMemberResponse updateMember(
            UUID classroomId,
            UUID memberId,
            UpdateClassroomMemberRequest request,
            UserPrincipal actor
    ) {
        Classroom classroom = findNonDeletedOrThrow(classroomId);
        assertCanManageClassroom(classroom, actor);

        ClassroomMember member = memberRepository.findByIdAndClassroomId(memberId, classroomId)
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_MEMBER_NOT_FOUND));

        if (member.getMemberRole() == ClassroomMemberRole.OWNER) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_INVALID, "Cannot modify classroom OWNER membership");
        }

        if (request.status() == null && request.memberRole() == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "At least one of status or memberRole must be provided");
        }

        User targetUser = userRepository.findById(member.getUserId()).orElse(null);

        if (request.status() != null) {
            ClassroomMemberStatus targetStatus = request.status();
            if (targetStatus == ClassroomMemberStatus.ACTIVE) {
                if (member.getStatus() != ClassroomMemberStatus.PENDING) {
                    throw new AppException(
                            ErrorCode.CLASSROOM_MEMBER_INVALID,
                            "Only PENDING members can be approved to ACTIVE"
                    );
                }
                if (member.getMemberRole() == ClassroomMemberRole.STUDENT) {
                    assertHasStudentCapacity(classroom);
                }
                member.setStatus(ClassroomMemberStatus.ACTIVE);
                member.setJoinedAt(Instant.now());
                member.setApprovedBy(actor.getId());
            } else if (targetStatus == ClassroomMemberStatus.REJECTED) {
                if (member.getStatus() != ClassroomMemberStatus.PENDING) {
                    throw new AppException(
                            ErrorCode.CLASSROOM_MEMBER_INVALID,
                            "Only PENDING members can be rejected"
                    );
                }
                member.setStatus(ClassroomMemberStatus.REJECTED);
                member.setApprovedBy(actor.getId());
            } else {
                throw new AppException(
                        ErrorCode.CLASSROOM_MEMBER_INVALID,
                        "Use DELETE endpoint to remove a member"
                );
            }
        }

        if (request.memberRole() != null && request.memberRole() != member.getMemberRole()) {
            assertOwnerOrAdmin(classroom, actor);
            if (request.memberRole() == ClassroomMemberRole.OWNER) {
                throw new AppException(ErrorCode.CLASSROOM_MEMBER_INVALID, "Cannot promote member to OWNER");
            }
            if (member.getStatus() != ClassroomMemberStatus.ACTIVE) {
                throw new AppException(
                        ErrorCode.CLASSROOM_MEMBER_INVALID,
                        "Only ACTIVE members can change role"
                );
            }
            if (request.memberRole() == ClassroomMemberRole.CO_TEACHER) {
                if (targetUser == null || (targetUser.getRole() != UserRole.TEACHER && targetUser.getRole() != UserRole.ADMIN)) {
                    throw new AppException(
                            ErrorCode.CLASSROOM_MEMBER_INVALID,
                            "Only users with TEACHER or ADMIN role can be assigned CO_TEACHER"
                    );
                }
            } else if (request.memberRole() == ClassroomMemberRole.STUDENT) {
                assertHasStudentCapacity(classroom);
            }
            member.setMemberRole(request.memberRole());
        }

        return toMemberResponse(memberRepository.save(member), targetUser);
    }

    @Override
    @Transactional
    public void removeMember(UUID classroomId, UUID memberId, UserPrincipal actor) {
        Classroom classroom = findNonDeletedOrThrow(classroomId);
        assertCanManageClassroom(classroom, actor);

        ClassroomMember member = memberRepository.findByIdAndClassroomId(memberId, classroomId)
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_MEMBER_NOT_FOUND));

        if (member.getMemberRole() == ClassroomMemberRole.OWNER) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_INVALID, "Cannot remove classroom OWNER");
        }
        if (member.getMemberRole() == ClassroomMemberRole.CO_TEACHER) {
            assertOwnerOrAdmin(classroom, actor);
        }
        if (member.getStatus() == ClassroomMemberStatus.REMOVED || member.getStatus() == ClassroomMemberStatus.REJECTED) {
            return;
        }

        member.setStatus(ClassroomMemberStatus.REMOVED);
        member.setRemovedAt(Instant.now());
        memberRepository.save(member);
    }

    @Override
    @Transactional
    public void leaveClassroom(UUID classroomId, UserPrincipal actor) {
        findNonDeletedOrThrow(classroomId);
        ClassroomMember member = memberRepository.findByClassroomIdAndUserIdAndStatusIn(
                        classroomId, actor.getId(), LIVE_MEMBER_STATUSES
                )
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_MEMBER_NOT_FOUND, "You are not a member of this classroom"));

        if (member.getMemberRole() == ClassroomMemberRole.OWNER) {
            throw new AppException(ErrorCode.CLASSROOM_MEMBER_INVALID, "Classroom OWNER cannot leave their own classroom");
        }

        member.setStatus(ClassroomMemberStatus.REMOVED);
        member.setRemovedAt(Instant.now());
        memberRepository.save(member);
    }

    @Override
    @Transactional
    public void deleteClassroom(UUID id, UserPrincipal actor) {
        Classroom classroom = findNonDeletedOrThrow(id);
        assertOwnerOrAdmin(classroom, actor);

        for (ClassroomDeletionHook hook : deletionHooks) {
            hook.assertCanDeleteClassroom(id);
        }

        classroom.setStatus(ClassroomStatus.DELETED);
        classroom.setDeletedAt(Instant.now());
        classroomRepository.save(classroom);

        for (ClassroomDeletionHook hook : deletionHooks) {
            hook.onClassroomDeleted(id);
        }
    }

    // ---- ClassroomMembershipProvider ----

    @Override
    public boolean isClassroomActive(UUID classroomId) {
        return classroomRepository.findByIdAndStatusNot(classroomId, ClassroomStatus.DELETED)
                .map(c -> c.getStatus() == ClassroomStatus.ACTIVE)
                .orElse(false);
    }

    @Override
    public boolean isActiveMember(UUID classroomId, UUID userId) {
        return memberRepository.existsByClassroomIdAndUserIdAndStatus(
                classroomId, userId, ClassroomMemberStatus.ACTIVE
        );
    }

    @Override
    public boolean isTeacherOrOwner(UUID classroomId, UUID userId) {
        ClassroomMemberRole role = findActiveRole(classroomId, userId);
        return isTeacherRole(role);
    }

    @Override
    public boolean isOwner(UUID classroomId, UUID userId) {
        return findActiveRole(classroomId, userId) == ClassroomMemberRole.OWNER;
    }

    @Override
    public List<UUID> findActiveClassroomIdsByUser(UUID userId) {
        return memberRepository.findByUserIdAndStatus(userId, ClassroomMemberStatus.ACTIVE).stream()
                .map(ClassroomMember::getClassroomId)
                .distinct()
                .toList();
    }

    @Override
    public List<UUID> findActiveStudentIds(UUID classroomId) {
        return memberRepository.findUserIdsByClassroomIdAndMemberRoleAndStatus(
                classroomId, ClassroomMemberRole.STUDENT, ClassroomMemberStatus.ACTIVE
        );
    }

    // ---- Helpers ----

    private Classroom findNonDeletedOrThrow(UUID id) {
        return classroomRepository.findByIdAndStatusNot(id, ClassroomStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.CLASSROOM_NOT_FOUND));
    }

    private ClassroomMemberRole findActiveRole(UUID classroomId, UUID userId) {
        return memberRepository.findByClassroomIdAndUserIdAndStatus(
                        classroomId, userId, ClassroomMemberStatus.ACTIVE
                )
                .map(ClassroomMember::getMemberRole)
                .orElse(null);
    }

    private ClassroomMemberRole assertCanRead(Classroom classroom, UserPrincipal actor) {
        ClassroomMemberRole myRole = findActiveRole(classroom.getId(), actor.getId());
        if (isAdmin(actor) || myRole != null) {
            return myRole;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have access to this classroom");
    }

    private ClassroomMemberRole assertCanManageClassroom(Classroom classroom, UserPrincipal actor) {
        ClassroomMemberRole myRole = findActiveRole(classroom.getId(), actor.getId());
        if (isAdmin(actor) || isTeacherRole(myRole)) {
            return myRole;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to manage this classroom");
    }

    private void assertOwnerOrAdmin(Classroom classroom, UserPrincipal actor) {
        if (isAdmin(actor) || classroom.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "Only the classroom owner or ADMIN can perform this action");
    }

    private void assertActiveStatus(Classroom classroom) {
        if (classroom.getStatus() != ClassroomStatus.ACTIVE) {
            throw new AppException(ErrorCode.CLASSROOM_INVALID_STATE, "Classroom is not ACTIVE");
        }
    }

    private void assertHasStudentCapacity(Classroom classroom) {
        if (classroom.getMaxStudents() == null) {
            return;
        }
        long currentStudents = memberRepository.countByClassroomIdAndMemberRoleAndStatus(
                classroom.getId(), ClassroomMemberRole.STUDENT, ClassroomMemberStatus.ACTIVE
        );
        if (currentStudents >= classroom.getMaxStudents()) {
            throw new AppException(ErrorCode.CLASSROOM_FULL);
        }
    }

    private User resolveTargetUser(AddClassroomMemberRequest request) {
        boolean hasUserId = request.userId() != null;
        boolean hasIdentifier = request.identifier() != null && !request.identifier().isBlank();
        if (hasUserId == hasIdentifier) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Provide exactly one of userId or identifier (email/username)"
            );
        }
        if (hasUserId) {
            return userRepository.findByIdAndStatusNot(request.userId(), UserStatus.DELETED)
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        }
        String idValue = request.identifier().trim();
        return userRepository.findByEmailIgnoreCaseAndStatusNot(idValue, UserStatus.DELETED)
                .or(() -> userRepository.findByUsernameIgnoreCaseAndStatusNot(idValue, UserStatus.DELETED))
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "User not found for identifier: " + idValue));
    }

    private ClassroomDetailResponse buildDetailResponse(
            Classroom classroom,
            ClassroomMemberRole myRole,
            UserPrincipal actor
    ) {
        Map<UUID, MemberCounts> countsMap = loadMemberCounts(List.of(classroom.getId()));
        MemberCounts counts = countsMap.getOrDefault(classroom.getId(), MemberCounts.EMPTY);
        boolean canManage = isAdmin(actor) || isTeacherRole(myRole);

        String coverUrl = null;
        if (classroom.getCoverFileId() != null) {
            coverUrl = fileStorageService.resolvePresignedUrls(List.of(classroom.getCoverFileId()), null)
                    .get(classroom.getCoverFileId());
        }

        return new ClassroomDetailResponse(
                classroom.getId(),
                classroom.getNumericId(),
                classroom.getName(),
                classroom.getCode(),
                classroom.getSubject(),
                classroom.getGrade(),
                classroom.getSchoolYear(),
                classroom.getDescription(),
                classroom.getCoverFileId(),
                coverUrl,
                canManage ? classroom.getJoinCode() : null,
                classroom.isJoinCodeEnabled(),
                classroom.isApprovalRequired(),
                classroom.getMaxStudents(),
                classroom.getStatus(),
                classroom.getOwnerId(),
                myRole,
                counts.studentCount(),
                counts.teacherCount(),
                canManage ? counts.pendingCount() : 0L,
                classroom.getVersion(),
                classroom.getCreatedAt(),
                classroom.getUpdatedAt()
        );
    }

    private Map<UUID, MemberCounts> loadMemberCounts(Collection<UUID> classroomIds) {
        if (classroomIds.isEmpty()) {
            return Map.of();
        }
        List<ClassroomMemberCountProjection> rows = memberRepository.countGroupedByClassroomIds(
                classroomIds, LIVE_MEMBER_STATUSES
        );
        Map<UUID, long[]> acc = new HashMap<>();
        for (ClassroomMemberCountProjection row : rows) {
            long[] bucket = acc.computeIfAbsent(row.getClassroomId(), k -> new long[3]);
            if (row.getStatus() == ClassroomMemberStatus.PENDING) {
                bucket[2] += row.getTotal();
            } else if (row.getMemberRole() == ClassroomMemberRole.STUDENT) {
                bucket[0] += row.getTotal();
            } else if (TEACHER_ROLES.contains(row.getMemberRole())) {
                bucket[1] += row.getTotal();
            }
        }
        Map<UUID, MemberCounts> result = new HashMap<>(acc.size());
        acc.forEach((cid, b) -> result.put(cid, new MemberCounts(b[0], b[1], b[2])));
        return result;
    }

    private ClassroomMemberResponse toMemberResponse(ClassroomMember member, User user) {
        return new ClassroomMemberResponse(
                member.getId(),
                member.getClassroomId(),
                member.getUserId(),
                user != null ? user.getUsername() : null,
                user != null ? user.getFullName() : null,
                user != null ? user.getEmail() : null,
                user != null ? user.getAvatarUrl() : null,
                member.getMemberRole(),
                member.getStatus(),
                member.getJoinedAt(),
                member.getApprovedBy(),
                member.getRemovedAt(),
                member.getCreatedAt()
        );
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }

    private boolean isTeacherRole(ClassroomMemberRole role) {
        return role != null && TEACHER_ROLES.contains(role);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private record MemberCounts(long studentCount, long teacherCount, long pendingCount) {
        static final MemberCounts EMPTY = new MemberCounts(0L, 0L, 0L);
    }
}

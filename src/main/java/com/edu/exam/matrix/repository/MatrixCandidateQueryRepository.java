package com.edu.exam.matrix.repository;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import com.edu.exam.question.entity.QuestionType;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Truy vấn ứng viên siêu nhẹ phục vụ thuật toán sinh đề từ ma trận:
 * <ul>
 *   <li>Không load các cột JSONB nặng ({@code content}, {@code payload}, {@code introduction}, {@code answer}, {@code solution}).</li>
 *   <li>Mọi truy vấn đều có {@code ORDER BY id ASC} (và câu con theo {@code group_id, order_index, id}) để đảm bảo {@code seed} tái lập 100%.</li>
 *   <li>Nhóm câu hỏi bắt buộc có ≥ 1 câu con và <b>mọi câu con chưa bị xóa đều phải {@code ACTIVE}</b> (và truy cập được với actor).</li>
 * </ul>
 */
@Repository
@RequiredArgsConstructor
public class MatrixCandidateQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public record SingleQuestionCandidate(
            UUID id,
            Long numericId,
            QuestionType type,
            Integer difficultyLevel,
            UUID topicId,
            String subject,
            String grade,
            UUID ownerId,
            ContentVisibility visibility,
            BigDecimal defaultPoints,
            boolean hasAnswer,
            boolean hasSolution,
            Set<String> tagsLowerCase
    ) {
    }

    public record GroupCandidate(
            UUID id,
            Long numericId,
            UUID topicId,
            String subject,
            String grade,
            UUID ownerId,
            ContentVisibility visibility,
            BigDecimal defaultPoints,
            Set<String> tagsLowerCase,
            List<UUID> childQuestionIds,
            int childCount,
            Set<QuestionType> childQuestionTypes,
            List<Integer> childDifficultyLevels,
            Map<Integer, Integer> difficultyDistribution,
            Double averageDifficultyLevel,
            Integer computedDifficultyLevel,
            boolean allChildrenHaveAnswer,
            boolean allChildrenHaveSolution
    ) {
    }

    private record RawGroupRow(
            UUID id,
            Long numericId,
            UUID topicId,
            String subject,
            String grade,
            UUID ownerId,
            ContentVisibility visibility,
            BigDecimal defaultPoints,
            Set<String> tagsLowerCase
    ) {
    }

    private record RawGroupChildRow(
            UUID groupId,
            UUID questionId,
            String status,
            QuestionType type,
            Integer difficultyLevel,
            UUID ownerId,
            ContentVisibility visibility,
            boolean hasAnswer,
            boolean hasSolution
    ) {
    }

    public List<SingleQuestionCandidate> findSingleQuestionCandidates(
            UUID actorId,
            boolean canManageAll,
            MatrixVisibilityScope scope
    ) {
        MatrixVisibilityScope effectiveScope = scope != null ? scope : MatrixVisibilityScope.ALL_ACCESSIBLE;
        StringBuilder sql = new StringBuilder("""
                SELECT q.id,
                       q.numeric_id,
                       q.type,
                       q.difficulty_level,
                       q.topic_id,
                       q.subject,
                       q.grade,
                       q.owner_id,
                       q.visibility,
                       q.default_points,
                       (q.answer IS NOT NULL) AS has_answer,
                       (q.solution IS NOT NULL AND jsonb_typeof(q.solution) = 'array' AND jsonb_array_length(q.solution) > 0) AS has_solution,
                       CASE
                           WHEN q.tags IS NOT NULL AND jsonb_typeof(q.tags) = 'array'
                               THEN ARRAY(SELECT jsonb_array_elements_text(q.tags))
                           ELSE ARRAY[]::text[]
                       END AS tags_arr
                FROM questions q
                WHERE q.status = 'ACTIVE'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM question_group_items qgi
                      WHERE qgi.question_id = q.id
                  )
                """);
        List<Object> params = new ArrayList<>();
        appendVisibilityPredicate(sql, params, "q", actorId, canManageAll, effectiveScope);
        sql.append(" ORDER BY q.id ASC");

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new SingleQuestionCandidate(
                        rs.getObject("id", UUID.class),
                        rs.getLong("numeric_id"),
                        QuestionType.valueOf(rs.getString("type")),
                        getNullableInt(rs, "difficulty_level"),
                        rs.getObject("topic_id", UUID.class),
                        rs.getString("subject"),
                        rs.getString("grade"),
                        rs.getObject("owner_id", UUID.class),
                        ContentVisibility.valueOf(rs.getString("visibility")),
                        rs.getBigDecimal("default_points"),
                        rs.getBoolean("has_answer"),
                        rs.getBoolean("has_solution"),
                        readTagsLowerCase(rs)
                ),
                params.toArray()
        );
    }

    public List<GroupCandidate> findQuestionGroupCandidates(
            UUID actorId,
            boolean canManageAll,
            MatrixVisibilityScope scope
    ) {
        MatrixVisibilityScope effectiveScope = scope != null ? scope : MatrixVisibilityScope.ALL_ACCESSIBLE;
        StringBuilder groupSql = new StringBuilder("""
                SELECT g.id,
                       g.numeric_id,
                       g.topic_id,
                       g.subject,
                       g.grade,
                       g.owner_id,
                       g.visibility,
                       g.default_points,
                       CASE
                           WHEN g.tags IS NOT NULL AND jsonb_typeof(g.tags) = 'array'
                               THEN ARRAY(SELECT jsonb_array_elements_text(g.tags))
                           ELSE ARRAY[]::text[]
                       END AS tags_arr
                FROM question_groups g
                WHERE g.status = 'ACTIVE'
                """);
        List<Object> params = new ArrayList<>();
        appendVisibilityPredicate(groupSql, params, "g", actorId, canManageAll, effectiveScope);
        groupSql.append(" ORDER BY g.id ASC");

        List<RawGroupRow> rawGroups = jdbcTemplate.query(
                groupSql.toString(),
                (rs, rowNum) -> new RawGroupRow(
                        rs.getObject("id", UUID.class),
                        rs.getLong("numeric_id"),
                        rs.getObject("topic_id", UUID.class),
                        rs.getString("subject"),
                        rs.getString("grade"),
                        rs.getObject("owner_id", UUID.class),
                        ContentVisibility.valueOf(rs.getString("visibility")),
                        rs.getBigDecimal("default_points"),
                        readTagsLowerCase(rs)
                ),
                params.toArray()
        );

        if (rawGroups.isEmpty()) {
            return List.of();
        }

        UUID[] groupIdArray = rawGroups.stream().map(RawGroupRow::id).toArray(UUID[]::new);
        String childSql = """
                SELECT qgi.group_id,
                       q.id AS question_id,
                       q.status,
                       q.type,
                       q.difficulty_level,
                       q.owner_id,
                       q.visibility,
                       (q.answer IS NOT NULL) AS has_answer,
                       (q.solution IS NOT NULL AND jsonb_typeof(q.solution) = 'array' AND jsonb_array_length(q.solution) > 0) AS has_solution
                FROM question_group_items qgi
                JOIN questions q ON q.id = qgi.question_id
                WHERE qgi.group_id = ANY(?)
                  AND q.status <> 'DELETED'
                ORDER BY qgi.group_id ASC, qgi.order_index ASC, qgi.id ASC
                """;

        Map<UUID, List<RawGroupChildRow>> childrenByGroupId = new LinkedHashMap<>();
        jdbcTemplate.query(
                con -> {
                    var ps = con.prepareStatement(childSql);
                    Array pgArray = con.createArrayOf("uuid", groupIdArray);
                    ps.setArray(1, pgArray);
                    return ps;
                },
                rs -> {
                    UUID groupId = rs.getObject("group_id", UUID.class);
                    RawGroupChildRow child = new RawGroupChildRow(
                            groupId,
                            rs.getObject("question_id", UUID.class),
                            rs.getString("status"),
                            QuestionType.valueOf(rs.getString("type")),
                            getNullableInt(rs, "difficulty_level"),
                            rs.getObject("owner_id", UUID.class),
                            ContentVisibility.valueOf(rs.getString("visibility")),
                            rs.getBoolean("has_answer"),
                            rs.getBoolean("has_solution")
                    );
                    childrenByGroupId.computeIfAbsent(groupId, k -> new ArrayList<>()).add(child);
                }
        );

        List<GroupCandidate> candidates = new ArrayList<>();
        for (RawGroupRow g : rawGroups) {
            List<RawGroupChildRow> children = childrenByGroupId.get(g.id());
            if (children == null || children.isEmpty()) {
                continue;
            }
            // Loại bỏ nhóm nếu có bất kỳ câu con nào không phải ACTIVE hoặc không được phép truy cập
            boolean valid = true;
            for (RawGroupChildRow child : children) {
                if (!"ACTIVE".equals(child.status())) {
                    valid = false;
                    break;
                }
                if (!isChildAccessible(child, actorId, canManageAll, effectiveScope)) {
                    valid = false;
                    break;
                }
            }
            if (!valid) {
                continue;
            }

            List<UUID> childIds = new ArrayList<>(children.size());
            Set<QuestionType> types = EnumSet.noneOf(QuestionType.class);
            List<Integer> difficultyLevels = new ArrayList<>(children.size());
            Map<Integer, Integer> distribution = new TreeMap<>();
            int sumDiff = 0;
            int countDiff = 0;
            boolean allHaveAnswer = true;
            boolean allHaveSolution = true;

            for (RawGroupChildRow child : children) {
                childIds.add(child.questionId());
                types.add(child.type());
                difficultyLevels.add(child.difficultyLevel());
                if (child.difficultyLevel() != null) {
                    distribution.merge(child.difficultyLevel(), 1, Integer::sum);
                    sumDiff += child.difficultyLevel();
                    countDiff++;
                }
                if (!child.hasAnswer()) {
                    allHaveAnswer = false;
                }
                if (!child.hasSolution()) {
                    allHaveSolution = false;
                }
            }

            Double avgDiff = countDiff > 0 ? ((double) sumDiff) / countDiff : null;
            Integer computedDiff = avgDiff != null ? (int) Math.round(avgDiff) : null;

            candidates.add(new GroupCandidate(
                    g.id(),
                    g.numericId(),
                    g.topicId(),
                    g.subject(),
                    g.grade(),
                    g.ownerId(),
                    g.visibility(),
                    g.defaultPoints(),
                    g.tagsLowerCase(),
                    Collections.unmodifiableList(childIds),
                    children.size(),
                    Collections.unmodifiableSet(types),
                    Collections.unmodifiableList(difficultyLevels),
                    Collections.unmodifiableMap(distribution),
                    avgDiff,
                    computedDiff,
                    allHaveAnswer,
                    allHaveSolution
            ));
        }

        return candidates;
    }

    private static void appendVisibilityPredicate(
            StringBuilder sql,
            List<Object> params,
            String alias,
            UUID actorId,
            boolean canManageAll,
            MatrixVisibilityScope scope
    ) {
        switch (scope) {
            case OWN_ONLY -> {
                sql.append(" AND ").append(alias).append(".owner_id = ?");
                params.add(actorId);
            }
            case PUBLIC_ONLY -> sql.append(" AND ").append(alias).append(".visibility = 'PUBLIC'");
            case ALL_ACCESSIBLE -> {
                if (!canManageAll) {
                    sql.append(" AND (")
                            .append(alias).append(".owner_id = ? OR ")
                            .append(alias).append(".visibility = 'PUBLIC')");
                    params.add(actorId);
                }
            }
        }
    }

    private static boolean isChildAccessible(
            RawGroupChildRow child,
            UUID actorId,
            boolean canManageAll,
            MatrixVisibilityScope scope
    ) {
        return switch (scope) {
            case OWN_ONLY -> child.ownerId().equals(actorId);
            case PUBLIC_ONLY -> child.visibility() == ContentVisibility.PUBLIC;
            case ALL_ACCESSIBLE -> canManageAll
                    || child.ownerId().equals(actorId)
                    || child.visibility() == ContentVisibility.PUBLIC;
        };
    }

    private static Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        int val = rs.getInt(column);
        return rs.wasNull() ? null : val;
    }

    private static Set<String> readTagsLowerCase(ResultSet rs) throws SQLException {
        Array arr = rs.getArray("tags_arr");
        if (arr == null) {
            return Set.of();
        }
        try {
            Object raw = arr.getArray();
            if (!(raw instanceof Object[] items) || items.length == 0) {
                return Set.of();
            }
            Set<String> result = new LinkedHashSet<>(items.length);
            for (Object item : items) {
                if (item != null) {
                    String trimmed = item.toString().trim();
                    if (!trimmed.isEmpty()) {
                        result.add(trimmed.toLowerCase(Locale.ROOT));
                    }
                }
            }
            return Collections.unmodifiableSet(result);
        } finally {
            arr.free();
        }
    }
}

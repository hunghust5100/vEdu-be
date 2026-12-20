package com.edu.exam.examsession.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exam_session_assignees",
        indexes = {
                @Index(name = "idx_exam_session_assignees_user_id", columnList = "user_id")
        }
)
public class ExamSessionAssignee extends BaseUuidEntity {

    @Column(name = "exam_session_id", nullable = false)
    private UUID examSessionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Builder.Default
    @Column(name = "extra_time_minutes", nullable = false)
    private int extraTimeMinutes = 0;

    @Builder.Default
    @Column(name = "extra_attempts", nullable = false)
    private int extraAttempts = 0;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;
}

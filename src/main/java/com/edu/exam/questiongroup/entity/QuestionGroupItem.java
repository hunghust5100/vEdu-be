package com.edu.exam.questiongroup.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Bảng liên kết logic (No-FK) sắp xếp các câu hỏi con thuộc một {@link QuestionGroup}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "question_group_items",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_question_group_items_group_question",
                        columnNames = {"group_id", "question_id"}
                )
        },
        indexes = {
                @Index(name = "idx_question_group_items_group_order", columnList = "group_id, order_index"),
                @Index(name = "idx_question_group_items_question_id", columnList = "question_id")
        }
)
public class QuestionGroupItem extends BaseUuidEntity {

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "points_override", precision = 8, scale = 2)
    private BigDecimal pointsOverride;
}

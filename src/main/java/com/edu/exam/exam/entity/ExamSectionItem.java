package com.edu.exam.exam.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Mục sắp xếp trong một {@link ExamSection}, cho phép câu hỏi lẻ ({@code QUESTION}) và nhóm câu hỏi
 * ({@code QUESTION_GROUP}) xen kẽ nhau theo đúng thứ tự trên đề thi (tham chiếu UUID logic, No-FK).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exam_section_items",
        indexes = {
                @Index(name = "idx_exam_section_items_section_order", columnList = "section_id, order_index"),
                @Index(name = "idx_exam_section_items_question_id", columnList = "question_id"),
                @Index(name = "idx_exam_section_items_group_id", columnList = "question_group_id")
        }
)
public class ExamSectionItem extends BaseUuidEntity {

    @Column(name = "section_id", nullable = false)
    private UUID sectionId;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 30)
    private ExamSectionItemType itemType;

    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "question_group_id")
    private UUID questionGroupId;

    @Column(name = "display_number", length = 30)
    private String displayNumber;

    @Column(name = "display_label", length = 120)
    private String displayLabel;

    @Column(name = "points_override", precision = 8, scale = 2)
    private BigDecimal pointsOverride;
}

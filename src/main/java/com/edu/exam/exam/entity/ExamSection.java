package com.edu.exam.exam.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.SourceReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Một thành phần / phần thi (PHẦN I, PHẦN II, Part A...) thuộc một {@link Exam} (tham chiếu {@code examId} logic, No-FK).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exam_sections",
        indexes = {
                @Index(name = "idx_exam_sections_exam_order", columnList = "exam_id, order_index")
        }
)
public class ExamSection extends BaseUuidEntity {

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "label", length = 120)
    private String label;

    @Column(name = "title", length = 255)
    private String title;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "introduction", columnDefinition = "jsonb")
    private List<ContentBlock> introduction;

    @Column(name = "points", precision = 8, scale = 2)
    private BigDecimal points;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_meta", columnDefinition = "jsonb")
    private SourceReference sourceMeta;
}

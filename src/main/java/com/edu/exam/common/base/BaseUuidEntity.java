package com.edu.exam.common.base;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * Lớp thực thể cơ sở sử dụng khóa chính UUID do JPA tự sinh tương thích với PostgreSQL.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseUuidEntity extends BaseEntity<UUID> {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;
}

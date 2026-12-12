package com.edu.exam.storage.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Thực thể quản lý metadata tệp tin lưu trên Object Storage, tách biệt ID nghiệp vụ khỏi vị trí vật lý trên S3.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "stored_files",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_stored_files_bucket_object_key", columnNames = {"bucket", "object_key"})
        },
        indexes = {
                @Index(name = "idx_stored_files_owner_id", columnList = "owner_id"),
                @Index(name = "idx_stored_files_category", columnList = "category"),
                @Index(name = "idx_stored_files_status", columnList = "status"),
                @Index(name = "idx_stored_files_status_created_at", columnList = "status, created_at")
        }
)
public class StoredFile extends BaseUuidEntity {

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "stored_filename", nullable = false, length = 255)
    private String storedFilename;

    @Column(name = "bucket", nullable = false, length = 100)
    private String bucket;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(name = "storage_provider", nullable = false, length = 30)
    private String storageProvider;

    @Column(name = "content_type", nullable = false, length = 150)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "checksum_sha256", length = 64)
    private String checksumSha256;

    @Column(name = "etag", length = 128)
    private String etag;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private FileCategory category;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    private FileVisibility visibility = FileVisibility.PRIVATE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private FileStatus status = FileStatus.ACTIVE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}

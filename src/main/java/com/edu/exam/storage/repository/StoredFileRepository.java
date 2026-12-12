package com.edu.exam.storage.repository;

import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.StoredFile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn metadata tệp tin {@link StoredFile} hỗ trợ lọc động và dọn dẹp theo lô.
 */
public interface StoredFileRepository
        extends JpaRepository<StoredFile, UUID>, JpaSpecificationExecutor<StoredFile> {

    List<StoredFile> findByStatusAndCreatedAtBefore(FileStatus status, Instant cutoff, Pageable pageable);
}

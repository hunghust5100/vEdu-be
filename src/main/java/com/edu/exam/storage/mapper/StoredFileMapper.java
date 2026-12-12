package com.edu.exam.storage.mapper;

import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.StoredFile;
import org.springframework.stereotype.Component;

/**
 * Chuyển đổi dữ liệu giữa thực thể {@link StoredFile} và các DTO phản hồi.
 */
@Component
public class StoredFileMapper {

    public FileResponse toResponse(StoredFile file) {
        return new FileResponse(
                file.getId(),
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSizeBytes(),
                file.getChecksumSha256(),
                file.getEtag(),
                file.getCategory(),
                file.getVisibility(),
                file.getStatus(),
                file.getOwnerId(),
                file.getCreatedAt(),
                file.getUpdatedAt()
        );
    }
}

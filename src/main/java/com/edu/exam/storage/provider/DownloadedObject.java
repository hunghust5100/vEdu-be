package com.edu.exam.storage.provider;

import java.io.IOException;
import java.io.InputStream;

/**
 * Luồng dữ liệu tải về từ Object Storage kèm metadata, hỗ trợ đóng tài nguyên tự động.
 */
public record DownloadedObject(
        InputStream inputStream,
        String contentType,
        long contentLength,
        String etag
) implements AutoCloseable {

    @Override
    public void close() throws IOException {
        if (inputStream != null) {
            inputStream.close();
        }
    }
}

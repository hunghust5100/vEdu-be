package com.edu.exam.storage.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@ExtendWith(MockitoExtension.class)
class S3ObjectStorageClientTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Presigner s3Presigner;

    private S3ObjectStorageClient storageClient;

    @BeforeEach
    void setUp() {
        storageClient = new S3ObjectStorageClient(s3Client, s3Presigner);
    }

    @Test
    void ensureBucketExists_doesNotCreateWhenBucketAlreadyExists() {
        when(s3Client.headBucket(any(HeadBucketRequest.class)))
                .thenReturn(HeadBucketResponse.builder().build());

        storageClient.ensureBucketExists("exam-files");

        verify(s3Client, never()).createBucket(any(CreateBucketRequest.class));
    }

    @Test
    void ensureBucketExists_createsBucketWhenMissing() {
        when(s3Client.headBucket(any(HeadBucketRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("missing").build());

        storageClient.ensureBucketExists("exam-files");

        ArgumentCaptor<CreateBucketRequest> captor = ArgumentCaptor.forClass(CreateBucketRequest.class);
        verify(s3Client).createBucket(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo("exam-files");
    }

    @Test
    void putObject_uploadsAndStripsEtagQuotes() {
        byte[] data = "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("\"abc123\"").build());

        StoredObjectMetadata result = storageClient.putObject(new PutObjectCommand(
                "exam-files",
                "exam-documents/2026/12/test.pdf",
                "application/pdf",
                data.length,
                () -> new ByteArrayInputStream(data),
                Map.of("category", "EXAM_DOCUMENT")
        ));

        assertThat(result.etag()).isEqualTo("abc123");
        assertThat(result.bucket()).isEqualTo("exam-files");
        assertThat(result.objectKey()).isEqualTo("exam-documents/2026/12/test.pdf");
        assertThat(result.contentLength()).isEqualTo(data.length);
    }

    @Test
    void headObject_returnsEmptyWhenNotFound() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("not found").build());

        Optional<StoredObjectMetadata> result = storageClient.headObject("exam-files", "missing.pdf");

        assertThat(result).isEmpty();
    }

    @Test
    void headObject_returnsMetadataWhenPresent() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder()
                        .eTag("\"etag-value\"")
                        .contentLength(2048L)
                        .contentType("application/pdf")
                        .build());

        Optional<StoredObjectMetadata> result = storageClient.headObject("exam-files", "a.pdf");

        assertThat(result).isPresent();
        assertThat(result.get().etag()).isEqualTo("etag-value");
        assertThat(result.get().contentLength()).isEqualTo(2048L);
    }

    @Test
    void deleteObject_ignoresMissingKey() {
        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("gone").build());

        storageClient.deleteObject("exam-files", "gone.pdf");
    }

    @Test
    void generatePresignedGetAndPutUrls_delegateToPresigner() throws Exception {
        Instant expiresAt = Instant.parse("2026-12-12T16:00:00Z");

        PresignedGetObjectRequest getPresigned = mock(PresignedGetObjectRequest.class);
        when(getPresigned.url()).thenReturn(URI.create("http://localhost:9000/exam-files/a.pdf?sig=1").toURL());
        when(getPresigned.expiration()).thenReturn(expiresAt);
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(getPresigned);

        PresignedUrlResult getResult = storageClient.generatePresignedGetUrl(
                "exam-files",
                "a.pdf",
                Duration.ofMinutes(15),
                "attachment; filename=\"a.pdf\"",
                "application/pdf"
        );
        assertThat(getResult.url()).contains("exam-files/a.pdf");
        assertThat(getResult.expiresAt()).isEqualTo(expiresAt);

        PresignedPutObjectRequest putPresigned = mock(PresignedPutObjectRequest.class);
        when(putPresigned.url()).thenReturn(URI.create("http://localhost:9000/exam-files/b.pdf?sig=2").toURL());
        when(putPresigned.expiration()).thenReturn(expiresAt);
        when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(putPresigned);

        PresignedUrlResult putResult = storageClient.generatePresignedPutUrl(
                "exam-files",
                "b.pdf",
                "application/pdf",
                Duration.ofMinutes(10)
        );
        assertThat(putResult.url()).contains("exam-files/b.pdf");
        assertThat(putResult.requiredHeaders()).containsEntry("Content-Type", "application/pdf");
    }

    @Test
    void generateInternalPresignedGetUrl_usesInternalPresigner() throws Exception {
        S3Presigner internalPresigner = mock(S3Presigner.class);
        S3ObjectStorageClient splitClient = new S3ObjectStorageClient(s3Client, s3Presigner, internalPresigner);
        Instant expiresAt = Instant.parse("2026-12-12T16:00:00Z");

        PresignedGetObjectRequest internalReq = mock(PresignedGetObjectRequest.class);
        when(internalReq.url())
                .thenReturn(URI.create("http://host.docker.internal:9000/exam-files/a.pdf?sig=int").toURL());
        when(internalReq.expiration()).thenReturn(expiresAt);
        when(internalPresigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(internalReq);

        PresignedUrlResult result = splitClient.generateInternalPresignedGetUrl(
                "exam-files",
                "a.pdf",
                Duration.ofMinutes(30),
                "attachment; filename=\"a.pdf\"",
                "application/pdf"
        );

        assertThat(result.url()).startsWith("http://host.docker.internal:9000/");
        verify(internalPresigner).presignGetObject(any(GetObjectPresignRequest.class));
        verify(s3Presigner, never()).presignGetObject(any(GetObjectPresignRequest.class));
    }
}

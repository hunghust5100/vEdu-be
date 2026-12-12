package com.edu.exam.content.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentBlock.AudioBlock;
import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.content.model.ContentBlock.MathBlock;
import com.edu.exam.content.model.ContentBlock.TableBlock;
import com.edu.exam.content.model.ContentBlock.TableCell;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentBlock.VideoBlock;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.storage.service.FileStorageService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ContentBlockServiceTest {

    @Mock
    private FileStorageService fileStorageService;

    private ContentBlockService contentBlockService;

    @BeforeEach
    void setUp() {
        contentBlockService = new ContentBlockService(fileStorageService);
    }

    @Test
    void normalizeAndCollectMedia_stripsResolvedUrlsAndCollectsPrefixes() {
        UUID imgId = UUID.randomUUID();
        UUID audioId = UUID.randomUUID();
        UUID videoId = UUID.randomUUID();
        UUID posterId = UUID.randomUUID();

        List<ContentBlock> input = List.of(
                new TextBlock("Quan sát video và điền [[blank:1]] và [[blank:2]]"),
                new MathBlock("x^2 + 1 = 0"),
                new ImageBlock(imgId, null, "http://stale-url", "alt", "Hình 1", "graph", null),
                new AudioBlock(audioId, null, "http://stale-audio", "Track 1", null, 30),
                new VideoBlock(videoId, null, "http://stale-video", posterId, "http://stale-poster", "Clip 1", "Thí nghiệm", 90),
                new TableBlock("Bảng 1", true, List.of(
                        List.of(new TableCell(List.of(new TextBlock("Ô [[blank:3]]")), 1, 1))
                ))
        );

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> normalized = contentBlockService.normalizeAndCollectMedia(
                input, true, "content", mediaCollector
        );

        assertThat(mediaCollector)
                .containsEntry(imgId, "image/")
                .containsEntry(audioId, "audio/")
                .containsEntry(videoId, "video/")
                .containsEntry(posterId, "image/");

        ImageBlock normalizedImg = (ImageBlock) normalized.get(2);
        assertThat(normalizedImg.resolvedUrl()).isNull();

        VideoBlock normalizedVideo = (VideoBlock) normalized.get(4);
        assertThat(normalizedVideo.resolvedUrl()).isNull();
        assertThat(normalizedVideo.posterResolvedUrl()).isNull();

        assertThat(contentBlockService.extractBlankKeys(normalized)).containsExactly("1", "2", "3");
        assertThat(contentBlockService.extractPlainText(normalized))
                .contains("Quan sát video", "x^2 + 1 = 0", "Hình 1", "Track 1", "Thí nghiệm", "Bảng 1");

        List<ContentBlock> enriched = contentBlockService.enrichMediaUrls(
                normalized,
                Map.of(imgId, "https://minio/img", videoId, "https://minio/vid", posterId, "https://minio/poster")
        );
        assertThat(((ImageBlock) enriched.get(2)).resolvedUrl()).isEqualTo("https://minio/img");
        assertThat(((VideoBlock) enriched.get(4)).resolvedUrl()).isEqualTo("https://minio/vid");
        assertThat(((VideoBlock) enriched.get(4)).posterResolvedUrl()).isEqualTo("https://minio/poster");
    }

    @Test
    void normalizeAndCollectMedia_rejectsEmptyRequiredContentOrMissingImageSource() {
        assertThatThrownBy(() -> contentBlockService.normalizeAndCollectMedia(
                List.of(), true, "content", new LinkedHashMap<>()
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONTENT_INVALID);

        assertThatThrownBy(() -> contentBlockService.normalizeAndCollectMedia(
                List.of(new ImageBlock(null, "  ", null, null, null, null, null)),
                true,
                "content",
                new LinkedHashMap<>()
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONTENT_INVALID);
    }
}

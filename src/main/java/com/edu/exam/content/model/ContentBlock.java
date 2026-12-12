package com.edu.exam.content.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.UUID;

/**
 * Khối nội dung giàu (Rich Content Block) dùng chung cho hướng dẫn đề, giới thiệu phần, ngữ liệu nhóm câu hỏi,
 * đề bài, phương án lựa chọn, lời giải và biểu điểm — tương thích exam.schema.json và mở rộng hỗ trợ Video + fileId.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ContentBlock.TextBlock.class, name = "text"),
        @JsonSubTypes.Type(value = ContentBlock.MathBlock.class, name = "math"),
        @JsonSubTypes.Type(value = ContentBlock.ImageBlock.class, name = "image"),
        @JsonSubTypes.Type(value = ContentBlock.AudioBlock.class, name = "audio"),
        @JsonSubTypes.Type(value = ContentBlock.VideoBlock.class, name = "video"),
        @JsonSubTypes.Type(value = ContentBlock.TableBlock.class, name = "table")
})
public sealed interface ContentBlock permits
        ContentBlock.TextBlock,
        ContentBlock.MathBlock,
        ContentBlock.ImageBlock,
        ContentBlock.AudioBlock,
        ContentBlock.VideoBlock,
        ContentBlock.TableBlock {

    record TextBlock(String text) implements ContentBlock {
    }

    record MathBlock(String latex) implements ContentBlock {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ImageBlock(
            UUID fileId,
            String src,
            String resolvedUrl,
            String alt,
            String caption,
            String kind,
            SourceReference source
    ) implements ContentBlock {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AudioBlock(
            UUID fileId,
            String src,
            String resolvedUrl,
            String label,
            String transcript,
            Integer durationSeconds
    ) implements ContentBlock {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record VideoBlock(
            UUID fileId,
            String src,
            String resolvedUrl,
            UUID posterFileId,
            String posterResolvedUrl,
            String label,
            String caption,
            Integer durationSeconds
    ) implements ContentBlock {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TableBlock(
            String caption,
            Boolean header,
            List<List<TableCell>> rows
    ) implements ContentBlock {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TableCell(
            List<ContentBlock> content,
            Integer colSpan,
            Integer rowSpan
    ) {
    }
}

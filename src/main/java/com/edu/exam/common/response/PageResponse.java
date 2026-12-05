package com.edu.exam.common.response;

import java.util.List;
import java.util.function.Function;
import lombok.Builder;
import lombok.Getter;
import org.springframework.data.domain.Page;

/**
 * Định dạng phản hồi phân trang chuẩn hóa, tách biệt khỏi cấu trúc serialize mặc định của Spring Data Page.
 *
 * @param <T> kiểu dữ liệu của từng phần tử trong danh sách
 */
@Getter
@Builder
public class PageResponse<T> {

    private final List<T> items;
    private final int page;
    private final int size;
    private final long totalElements;
    private final int totalPages;
    private final boolean hasNext;
    private final boolean hasPrevious;

    public static <T> PageResponse<T> from(Page<T> page) {
        return PageResponse.<T>builder()
                .items(page.getContent())
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    public static <S, T> PageResponse<T> from(Page<S> page, Function<S, T> mapper) {
        List<T> mappedItems = page.getContent().stream().map(mapper).toList();
        return PageResponse.<T>builder()
                .items(mappedItems)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }
}

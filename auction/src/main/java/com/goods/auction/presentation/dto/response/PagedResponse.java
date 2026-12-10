package com.goods.auction.presentation.dto.response;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

public record PagedResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {

    /** 조회한 페이지의 항목을 응답 형태로 바꾸고 페이지 정보는 그대로 옮긴다. */
    public static <E, T> PagedResponse<T> convertPage(Page<E> page, Function<E, T> converter) {
        return new PagedResponse<>(
                page.getContent().stream().map(converter).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext()
        );
    }
}

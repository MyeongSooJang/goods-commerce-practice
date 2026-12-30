package com.goods.payment.application.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record PagedResult<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {

    public PagedResult(Page<T> page) {
        this(page.getContent(),
             page.getNumber(),
             page.getSize(),
             page.getTotalElements(),
             page.getTotalPages(),
             page.hasNext());
    }
}

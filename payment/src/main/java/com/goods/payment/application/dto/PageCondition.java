package com.goods.payment.application.dto;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public record PageCondition(int page, int size) {

    private static final int MAX_SIZE = 100;

    public PageCondition {
        if (page < 0) {
            throw new IllegalArgumentException("페이지 번호는 0 이상이어야 합니다.");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("페이지 크기는 1 이상이어야 합니다.");
        }
        if (size > MAX_SIZE) {
            throw new IllegalArgumentException("페이지 크기는 100을 초과할 수 없습니다.");
        }
    }

    public Pageable toPageable(String sortBy) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, sortBy));
    }
}

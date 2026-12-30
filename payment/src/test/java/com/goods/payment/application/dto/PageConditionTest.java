package com.goods.payment.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@DisplayName("PageCondition 테스트")
class PageConditionTest {

    @Test
    @DisplayName("페이지 번호가 음수면 예외가 발생한다")
    void create_negativePage_throwsException() {
        assertThatThrownBy(() -> new PageCondition(-1, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("페이지 크기가 0이면 예외가 발생한다")
    void create_zeroSize_throwsException() {
        assertThatThrownBy(() -> new PageCondition(0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("페이지 크기가 100을 넘으면 예외가 발생한다")
    void create_sizeOverMax_throwsException() {
        assertThatThrownBy(() -> new PageCondition(0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("페이지 크기가 100이면 허용된다")
    void create_maxSize_succeeds() {
        assertThat(new PageCondition(0, 100).size()).isEqualTo(100);
    }

    @Test
    @DisplayName("지정한 필드의 내림차순 Pageable을 만든다")
    void toPageable_sortsDescendingBySortBy() {
        Pageable pageable = new PageCondition(2, 10).toPageable("requestedAt");

        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort().getOrderFor("requestedAt").getDirection()).isEqualTo(Sort.Direction.DESC);
    }
}

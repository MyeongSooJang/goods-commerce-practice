package com.goods.product.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.product.presentation.dto.request.ProductConvertRequest;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class JacksonConfigTest {

    private final JsonMapper jsonMapper = new JacksonConfig().objectMapper();

    @Test
    void 정수_가격은_그대로_읽는다() {
        assertThat(jsonMapper.readValue("{\"price\": 1000}", ProductConvertRequest.class).price()).isEqualTo(1_000L);
    }

    @Test
    void 소수_가격은_잘라_읽지_않고_거절한다() {
        assertThatThrownBy(() -> jsonMapper.readValue("{\"price\": 1000.5}", ProductConvertRequest.class))
                .isInstanceOf(JacksonException.class);
    }
}

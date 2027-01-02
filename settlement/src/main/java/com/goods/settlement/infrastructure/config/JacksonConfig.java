package com.goods.settlement.infrastructure.config;

import tools.jackson.databind.DeserializationFeature;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Jackson ObjectMapper 설정.
 * Spring Boot 4.0에서 ObjectMapper가 자동 등록되지 않으므로 명시적으로 빈을 등록한다.
 * - JavaTimeModule: LocalDateTime 등 Java 8 날짜/시간 타입 직렬화 지원
 * - WRITE_DATES_AS_TIMESTAMPS 비활성화: 날짜를 ISO-8601 문자열로 직렬화
 */
@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .build();
    }
}


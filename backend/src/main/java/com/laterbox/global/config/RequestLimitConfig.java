package com.laterbox.global.config;

import com.laterbox.global.security.RequestBodyLimitFilter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 요청 크기 상한 필터 등록. 서블릿 필터 가운데 가장 먼저 돌게 해 form 본문을 읽는 필터와 보안 필터보다 앞에서 막는다.
 */
@Configuration
@EnableConfigurationProperties(RequestLimitProperties.class)
public class RequestLimitConfig {

    @Bean
    public FilterRegistrationBean<RequestBodyLimitFilter> requestBodyLimitFilter(
            RequestLimitProperties properties,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        FilterRegistrationBean<RequestBodyLimitFilter> registration = new FilterRegistrationBean<>(
                new RequestBodyLimitFilter(properties.contentMaxBytes(), exceptionResolver));
        registration.addUrlPatterns("/api/articles/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}

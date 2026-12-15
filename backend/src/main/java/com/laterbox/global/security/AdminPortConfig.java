package com.laterbox.global.security;

import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 관리 포트를 연다. 앱을 하나 더 띄우지 않고 같은 Tomcat에 연결 문을 하나 더 둔다(Spring Boot "Enable Multiple Connectors").
 * Compose에서는 이 포트를 노트북 호스트에 매핑하지 않는다. Tailscale 컨테이너만 Docker 내부 네트워크로 연결한다(SEC-06).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AdminPortProperties.class)
public class AdminPortConfig {

    /**
     * 관리 포트 연결 문. 서버가 뜨면 실제 번호를 알 수 있도록 빈으로 들고 있는다.
     */
    @Bean
    public AdminPort adminPort(AdminPortProperties properties) {
        Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        connector.setPort(properties.port());
        return new AdminPort(connector);
    }

    /**
     * 내장 Tomcat에 관리 포트 연결 문을 더한다.
     */
    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> adminPortConnector(AdminPort adminPort) {
        return tomcat -> tomcat.addAdditionalConnectors(adminPort.connector());
    }

    /**
     * 경로를 포트별로 나누는 필터. 보안 필터보다 먼저 돌아, 공개 포트의 관리 경로는 로그인 여부와 상관없이 404가 된다.
     */
    @Bean
    public FilterRegistrationBean<PortRoutingFilter> portRoutingFilter(AdminPort adminPort,
                                                                      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        FilterRegistrationBean<PortRoutingFilter> registration =
                new FilterRegistrationBean<>(new PortRoutingFilter(adminPort, exceptionResolver));
        registration.setOrder(Integer.MIN_VALUE + 10); // Spring Security(-100)와 Spring Session보다 먼저
        return registration;
    }
}

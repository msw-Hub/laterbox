package com.laterbox.global.security;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.AbstractProtocol;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.net.InetAddress;
import java.net.UnknownHostException;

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
        // 1. 관리 포트 번호로 연결 문을 만든다
        Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        connector.setPort(properties.port());
        // 2. 받을 주소가 정해져 있으면 그 주소에서만 받는다.
        //    노트북에서는 api가 공개 연결망에도 붙어 있어, 주소를 묶지 않으면 cloudflared 쪽에서도 8081에 닿는다.
        //    관리 연결망 주소에만 묶으면 터널 대상을 잘못 적어도 연결 자체가 거부된다(SEC-06, Task 081 설계 검토)
        String address = properties.address();
        if (address != null && !address.isBlank()) {
            AbstractProtocol<?> protocol = (AbstractProtocol<?>) connector.getProtocolHandler();
            protocol.setAddress(toInetAddress(address.trim()));
        }
        return new AdminPort(connector);
    }

    /**
     * 설정에 적은 IP 문자열을 주소로 바꾼다. 잘못 적었으면 서버가 뜨지 않게 해 바로 드러나게 한다.
     */
    private static InetAddress toInetAddress(String address) {
        try {
            return InetAddress.getByName(address);
        } catch (UnknownHostException e) {
            throw new IllegalStateException("관리 포트 주소를 해석할 수 없습니다: " + address, e);
        }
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

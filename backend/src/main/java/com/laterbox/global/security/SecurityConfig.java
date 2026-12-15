package com.laterbox.global.security;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;

/**
 * 공개 포트의 보안 설정: 서버 세션 로그인, CSRF, 로그인하지 않은 요청의 401 (PRD SEC-03, SEC-04, docs/API.md 1.5).
 */
@Configuration
public class SecurityConfig {

    /**
     * 공개 포트 요청에 적용할 보안 규칙.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SecurityContextRepository securityContextRepository,
                                                   CsrfTokenRepository csrfTokenRepository) throws Exception {
        http
                // CSRF: SPA용 기본값(XSRF-TOKEN 쿠키, X-XSRF-TOKEN 헤더). 로그인·로그아웃에서 같은 저장소를 쓰려고 빈으로 넘긴다
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
                // 로그인은 컨트롤러에서 직접 하므로 기본 로그인 화면·Basic 인증·기본 로그아웃을 끈다
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                // 로그인하지 않은 요청을 세션에 저장해 두지 않는다. 저장하면 401마다 빈 세션이 DB에 생긴다
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .authorizeHttpRequests(auth -> auth
                        // 컨테이너가 넘긴 오류 처리(/error)는 막지 않는다. 막으면 필터가 거절한 400 등이 내용 없는 401로 바뀐다(Task 019 확인).
                        // 주소가 아니라 디스패치 종류로 열어, 밖에서 /error를 직접 부르는 요청은 막는다
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/demo").permitAll()
                        .anyRequest().authenticated())
                // 로그인하지 않은 요청은 /error로 넘겨 401 UNAUTHORIZED 형식으로 응답한다(ApiErrorController)
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        (request, response, authException) -> response.sendError(401)));
        return http.build();
    }

    /**
     * 로그인 정보를 세션에 저장하는 곳. 보안 필터와 로그인 컨트롤러가 같은 것을 쓴다.
     */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
                new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /**
     * CSRF 토큰 저장소. 화면 JavaScript가 읽어야 하므로 HttpOnly가 아니다(docs/API.md 2장).
     */
    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /**
     * 세션 쿠키 수명 연장 필터를 Spring Session 바로 뒤에 둔다. 세션을 읽을 수 있어야 하기 때문이다.
     */
    @Bean
    public FilterRegistrationBean<SessionCookieRefreshFilter> sessionCookieRefreshFilter(CookieSerializer cookieSerializer) {
        FilterRegistrationBean<SessionCookieRefreshFilter> registration =
                new FilterRegistrationBean<>(new SessionCookieRefreshFilter(cookieSerializer));
        registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER + 1);
        return registration;
    }
}

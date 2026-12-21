package com.laterbox.global.security;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.user.domain.enums.UserRole;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.util.List;

/**
 * 보안 설정: 서버 세션 로그인, CSRF, 로그인하지 않은 요청의 401 (PRD SEC-03, SEC-04, docs/API.md 1.5).
 * 관리 포트와 공개 포트에 규칙을 따로 둔다(SEC-06).
 */
@Configuration
@EnableConfigurationProperties(OriginProperties.class)
public class SecurityConfig {

    // 회원 관리 API 경로. 권한 규칙과 403 응답 구분이 같은 매처를 쓴다
    private static final PathPatternRequestMatcher ADMIN_API = PathPatternRequestMatcher.pathPattern("/api/admin/**");

    // 브라우저에 "우리 서버의 것만 실행·불러오라"고 알리는 규칙표(CSP, PRD 5.3, SEC-11).
    // 읽기 화면은 외부 글의 정제 HTML을 그리므로, 정제에 구멍이 나도 인라인·외부 스크립트가 실행되지 않게 한 겹 더 막는다.
    // 본문 이미지는 저장·표시하지 않으므로 img-src도 우리 서버로 좁힌다(docs/TECH.md 2절).
    // 화면도 이 서버가 함께 주므로(Task 105) 화면 HTML 응답에도 같은 값이 붙는다
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; "
            + "script-src 'self'; "
            + "style-src 'self'; "
            + "img-src 'self'; "
            + "connect-src 'self'; "
            + "object-src 'none'; "
            + "base-uri 'none'; "
            + "form-action 'self'; "
            + "frame-ancestors 'none'";

    /**
     * 관리 포트 요청에 적용할 보안 규칙. 관리 포트에서 로그인한 관리자만 통과한다(PRD SEC-06).
     */
    @Bean
    @Order(1)
    public SecurityFilterChain adminPortFilterChain(HttpSecurity http, AdminPort adminPort,
                                                    SecurityContextRepository securityContextRepository,
                                                    CsrfTokenRepository csrfTokenRepository,
                                                    AdminPortProperties adminPortProperties,
                                                    @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
            throws Exception {
        // 관리 포트로 들어온 요청만 이 규칙을 탄다. 공개 포트 요청은 아래 공개 규칙으로 간다
        http.securityMatcher(adminPort::isAdminRequest);
        applyCommon(http, securityContextRepository, csrfTokenRepository, adminPortProperties.allowedOrigins(), exceptionResolver);
        http
                // 공개 포트에서 만든 세션은 로그인하지 않은 것으로 본다
                .addFilterAfter(new AdminSessionFilter(), SecurityContextHolderFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/internal/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/internal/auth/login").permitAll()
                        // 관리 포트 로그인은 관리자만 성공하지만, 역할도 한 번 더 확인한다
                        .anyRequest().hasRole("ADMIN"));
        return http.build();
    }

    /**
     * 공개 포트 요청에 적용할 보안 규칙.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SecurityContextRepository securityContextRepository,
                                                   CsrfTokenRepository csrfTokenRepository,
                                                   OriginProperties originProperties,
                                                   @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
            throws Exception {
        applyCommon(http, securityContextRepository, csrfTokenRepository, originProperties.allowedOrigins(), exceptionResolver);
        http
                .authorizeHttpRequests(auth -> auth
                        // 컨테이너가 넘긴 오류 처리(/error)는 막지 않는다. 막으면 필터가 거절한 400 등이 내용 없는 401로 바뀐다(Task 019 확인).
                        // 주소가 아니라 디스패치 종류로 열어, 밖에서 /error를 직접 부르는 요청은 막는다
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // 관리 경로는 공개 포트에서 무조건 거절한다. 앞의 PortRoutingFilter가 404로 끝내지만 한 겹 더 둔다(SEC-06)
                        .requestMatchers("/internal/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/demo", "/api/auth/signup").permitAll()
                        // 로그아웃은 데모도 할 수 있다(docs/API.md 1.5). 회원가입도 Task 101에서 이 위에 둔다
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                        // 회원 관리는 관리자만. 데모 차단보다 앞에 두어 데모도 ADMIN_REQUIRED가 된다(SEC-09)
                        .requestMatchers(ADMIN_API).hasRole("ADMIN")
                        // 데모는 모든 변경 요청이 403이다(SEC-05). 경로가 아니라 메서드로 막아 앞으로 생길 변경 API에도 그대로 적용된다
                        .requestMatchers(HttpMethod.POST).access(notDemo())
                        .requestMatchers(HttpMethod.PUT).access(notDemo())
                        .requestMatchers(HttpMethod.PATCH).access(notDemo())
                        .requestMatchers(HttpMethod.DELETE).access(notDemo())
                        // 오류 처리 주소를 밖에서 직접 부르는 것은 계속 막는다. 컨테이너가 넘긴 오류(ERROR 디스패치)만 맨 위에서 연다
                        // 아래 화면 규칙보다 먼저 두어야 로그인 없이 /error를 불러 500과 error 로그를 만들 수 없다(Task 105 계획 검수 [1])
                        .requestMatchers("/error").authenticated()
                        // API 조회는 지금처럼 로그인이 필요하다. 끝 슬래시 없는 /api와 /%61pi 같은 인코딩 주소도
                        // 경로를 해석한 뒤 비교하므로 여기에 걸린다
                        .requestMatchers(HttpMethod.GET, "/api/**").authenticated()
                        // 그 밖의 GET은 화면 파일과 화면 주소다. 로그인 화면도 받아야 하므로 로그인 없이 연다(Task 105).
                        // 내용은 누구에게나 같은 화면 코드이고, 데이터는 위의 /api 규칙이 지킨다
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .anyRequest().authenticated());
        return http.build();
    }

    // 두 포트가 함께 쓰는 규칙: Origin·CSRF 검사, 컨트롤러 로그인, 401·403 응답 형식, CSP 헤더
    private static void applyCommon(HttpSecurity http, SecurityContextRepository securityContextRepository,
                                    CsrfTokenRepository csrfTokenRepository, List<String> allowedOrigins,
                                    HandlerExceptionResolver exceptionResolver) throws Exception {
        http
                // Origin 검사를 CSRF 토큰 검사 앞에 둔다(SEC-04). 허용 출처는 포트마다 다르다(docs/API.md 2장).
                // 빈으로 만들지 않아 서블릿 필터로 한 번 더 등록되지 않는다
                .addFilterBefore(new OriginCheckFilter(allowedOrigins, exceptionResolver), CsrfFilter.class)
                // CSRF: SPA용 기본값(XSRF-TOKEN 쿠키, X-XSRF-TOKEN 헤더). 로그인·로그아웃에서 같은 저장소를 쓰려고 빈으로 넘긴다
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
                // 로그인은 컨트롤러에서 직접 하므로 기본 로그인 화면·Basic 인증·기본 로그아웃을 끈다
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                // 로그인하지 않은 요청을 세션에 저장해 두지 않는다. 저장하면 401마다 빈 세션이 DB에 생긴다
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                // 기본 보안 헤더(X-Frame-Options 등)는 그대로 두고 CSP만 더한다. 화면 HTML 응답에도 붙는다(Task 105)
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY)))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                // 로그인하지 않은 요청은 /error로 넘겨 401 UNAUTHORIZED 형식으로 응답한다(ApiErrorController)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> response.sendError(401))
                        // CSRF 토큰 거절은 상태만으로 이유를 알 수 없으므로 CSRF_INVALID를 직접 정한다(docs/API.md 1.5)
                        .accessDeniedHandler((request, response, deniedException) -> {
                            if (deniedException instanceof CsrfException) {
                                exceptionResolver.resolveException(request, response, null,
                                        new BusinessException(ErrorCode.CSRF_INVALID, "CSRF 토큰 없음 또는 불일치"));
                                return;
                            }
                            // 회원 관리 API의 역할 거절은 데모를 포함해 ADMIN_REQUIRED다(docs/API.md 1.5)
                            if (ADMIN_API.matches(request)) {
                                exceptionResolver.resolveException(request, response, null,
                                        new BusinessException(ErrorCode.ADMIN_REQUIRED, "관리자가 아닌 회원 관리 요청"));
                                return;
                            }
                            // 데모의 변경 요청도 상태만으로는 구분되지 않아 DEMO_READ_ONLY를 직접 정한다
                            if (isDemo(SecurityContextHolder.getContext().getAuthentication())) {
                                exceptionResolver.resolveException(request, response, null,
                                        new BusinessException(ErrorCode.DEMO_READ_ONLY, "데모 계정의 변경 요청"));
                                return;
                            }
                            response.sendError(403);
                        }));
    }

    // 로그인했고 데모가 아닐 때만 통과. 로그인하지 않았으면 401, 데모면 403이 된다
    private static AuthorizationManager<RequestAuthorizationContext> notDemo() {
        return AuthorizationManagers.allOf(
                AuthenticatedAuthorizationManager.<RequestAuthorizationContext>authenticated(),
                AuthorizationManagers.not(AuthorityAuthorizationManager.<RequestAuthorizationContext>hasRole("DEMO")));
    }

    // 지금 요청의 사용자가 데모 계정인지 본다
    private static boolean isDemo(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getPrincipal() instanceof LoginUser loginUser
                && loginUser.role() == UserRole.DEMO;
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
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        // TLS는 Cloudflare에서 끝나 서버가 http로 받으므로 Secure를 직접 붙인다
        repository.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Lax"));
        return repository;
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

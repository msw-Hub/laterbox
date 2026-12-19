package com.laterbox.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * 화면 파일 제공: 이미지를 만들 때 넣어 둔 화면 빌드 결과(classpath:/static/)를 API와 같은 주소로 준다(PRD 8장, Task 105).
 * 화면 주소(/login, /articles/5 …)로 새로고침하면 그런 파일이 없으므로 index.html을 주고, 화면 코드가 주소에 맞는 화면을 그린다.
 * Spring Boot 기본 정적 파일 설정은 끄고(application.yaml spring.web.resources.add-mappings) 이 설정 하나만 쓴다.
 */
@Configuration
public class SpaResourceConfig implements WebMvcConfigurer {

    private static final String STATIC_LOCATION = "classpath:/static/"; // 화면 빌드 결과가 들어가는 곳(backend/Dockerfile)
    private static final String INDEX_HTML = "index.html";

    /**
     * 모든 주소를 정적 파일 처리기로 받고, 없는 파일은 아래 규칙으로 index.html 또는 404로 나눈다.
     * 컨트롤러(/api/**, /internal/**)가 먼저 주소를 가져가므로 여기에는 컨트롤러가 없는 주소만 온다.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC_LOCATION)
                // 캐시를 켜면(true) 찾은 결과를 상한 없이 기억해, 아무 주소나 보내는 요청마다 메모리가 늘어난다(계획 검수 [3])
                .resourceChain(false)
                .addResolver(new SpaResourceResolver());
    }

    /**
     * 첫 화면(/)은 index.html로 넘긴다. 정적 파일 처리기는 빈 경로를 찾기 전에 404로 끝내기 때문이다.
     */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/" + INDEX_HTML);
    }

    /**
     * 파일이 있으면 그 파일, 없으면 화면 주소일 때만 index.html을 돌려준다. null을 돌려주면 404 NOT_FOUND가 된다.
     * 예: assets/index-abc.js → 그 파일, articles/5 → index.html, api/nope·assets/missing.js·wp-login.php → 404
     */
    static class SpaResourceResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            // 1. API·관리 경로는 화면으로 바꾸지 않는다. 없는 API가 HTML로 응답하면 화면이 오류를 알아보지 못한다
            if (isApiOrAdminPath(resourcePath)) {
                return null;
            }

            // 2. 실제 파일이 있으면 그 파일을 준다. 상위 폴더로 빠져나가는 경로 검사는 부모 메서드가 한다
            Resource resource = super.getResource(resourcePath, location);
            if (resource != null) {
                return resource;
            }

            // 3. 확장자가 있는 주소는 없는 파일이다. index.html을 주면 JS·CSS 자리에 HTML이 들어가므로 404로 둔다
            if (hasExtension(resourcePath)) {
                return null;
            }

            // 4. 나머지는 화면 주소다. index.html이 없는 환경(화면을 넣지 않은 빌드)이면 null이 되어 404다
            return super.getResource(INDEX_HTML, location);
        }

        // "api", "api/…", "internal", "internal/…" 인지 본다. 끝 슬래시 없는 /api 도 빼야 한다(계획 검수 [3]).
        // internal 쪽은 테스트를 두지 않았다. 공개 포트에서는 PortRoutingFilter가 먼저 404로 끝내고, 관리 포트에서 깨져도
        // 로그인한 관리자가 없는 관리 주소에 404 JSON 대신 화면 HTML을 받는 것뿐이기 때문이다(PR #121 검수 [1], 개발자 결정)
        private static boolean isApiOrAdminPath(String resourcePath) {
            if (resourcePath.equals("api") || resourcePath.startsWith("api/")) {
                return true;
            }
            return resourcePath.equals("internal") || resourcePath.startsWith("internal/");
        }

        // 마지막 조각(파일 이름)에 점이 있는지 본다. articles/5 → false, assets/a.js → true
        private static boolean hasExtension(String resourcePath) {
            String lastSegment = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
            return lastSegment.contains(".");
        }
    }
}

package com.laterbox.global.config;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 화면을 백엔드가 함께 줄 때의 사고를 막는다(PRD 8장, SEC-11, Task 105).
 * 로그인 화면조차 401이라 아무도 못 들어오는 것, 새로고침하면 404인 것, 없는 API·JS가 화면 HTML로 응답하는 것,
 * 화면을 열면서 API 보호가 같이 풀리는 것, 화면 응답에 CSP가 빠지는 것.
 * 로그인 전 요청은 실제 포트로 보낸다. 첫 화면(/)의 forward와 401 본문은 MockMvc가 실행하지 않기 때문이다.
 */
class SpaResourceIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String SCREEN_MARKER = "laterbox-test-screen"; // 테스트용 index.html의 제목
    private static final String ASSET_MARKER = "laterbox-test-asset";   // 테스트용 assets/app.js의 내용

    @Autowired
    MockMvc mockMvc;

    @LocalServerPort
    int publicPort;

    @ParameterizedTest
    @CsvSource({
            "/,                   200, SCREEN", // 첫 화면: 로그인 전에도 화면 파일을 받는다
            "/login,              200, SCREEN", // 로그인 화면 주소로 새로고침
            "/articles/5,         200, SCREEN", // 화면 주소로 새로고침 → 그런 파일이 없어도 index.html
            "/assets/app.js,      200, ASSET",  // 있는 파일은 그 파일 그대로
            "/assets/missing.js,  404, NONE",   // 없는 JS에 HTML을 주면 화면이 깨진다
            "/wp-login.php,       404, NONE",   // 확장자가 있는 없는 주소(스캐너가 흔히 두드리는 주소)
            "/api/no-such-api,    401, NONE",   // API는 화면을 열어도 여전히 로그인이 필요하다
            "/api,                401, NONE",   // 끝 슬래시 없는 /api도 같다
            "/%61pi/auth/me,      401, NONE",   // 인코딩한 /api로 보호를 피할 수 없다
            "/error,              401, NONE"    // 오류 처리 주소를 밖에서 직접 부를 수 없다
    })
    void 로그인_전에는_화면만_열리고_API는_막힌다(String path, int expectedStatus, String expectedBody) throws Exception {
        // given: 실제 공개 포트로 로그인하지 않은 GET 요청
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + publicPort + path)).GET().build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then: 상태와 본문
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        if (expectedBody.equals("SCREEN")) {
            assertThat(response.body()).contains(SCREEN_MARKER);
            // 화면 HTML 응답에도 CSP가 붙어야 외부 글 속 스크립트가 실행되지 않는다(SEC-11)
            assertThat(response.headers().firstValue("Content-Security-Policy")).hasValue(
                    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; "
                            + "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
        }
        if (expectedBody.equals("ASSET")) {
            assertThat(response.body()).contains(ASSET_MARKER);
        }
        if (expectedBody.equals("NONE")) {
            assertThat(response.body()).doesNotContain(SCREEN_MARKER);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "/api/no-such-api", // 없는 API
            "/api"              // 끝 슬래시 없는 /api
    })
    void 로그인한_뒤에도_없는_API는_화면이_아니라_404_오류_형식이다(String path) throws Exception {
        // given: 로그인한 세션(데모로 로그인해 401을 지나 새로고침 규칙까지 닿게 한다)
        MvcResult login = mockMvc.perform(post("/api/auth/demo").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = lastSessionCookie(login);

        // when, then
        mockMvc.perform(get(path).cookie(session))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    // 한 응답에 SESSION 쿠키가 둘 올 수 있어 브라우저처럼 마지막 것을 쓴다
    private Cookie lastSessionCookie(MvcResult result) {
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }
}

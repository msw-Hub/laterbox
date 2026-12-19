package com.laterbox.global.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 공통 응답·오류 형식이 어긋나 프론트가 errorCode로 화면을 정하지 못하거나,
 * 내부 메시지가 응답으로 새는 사고를 막는다. DB 없이 웹 계층만 띄운다.
 */
@WebMvcTest(ErrorTestController.class)
@AutoConfigureMockMvc(addFilters = false) // 보안 필터는 이 Task 범위가 아니다
@Import({GlobalExceptionHandler.class, ApiErrorController.class})
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 성공_응답은_data로만_감싸고_본문이_없으면_data가_null이다() throws Exception {
        // given
        // when
        // then
        mockMvc.perform(get("/test/ok"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"data\":{\"id\":\"a1\"}}"));
        mockMvc.perform(get("/test/empty"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"data\":null}"));
    }

    @Test
    void BusinessException은_ErrorCode의_상태와_고정_문구로_응답하고_로그용_설명과_instance는_나가지_않는다() throws Exception {
        // given
        // when
        MvcResult result = mockMvc.perform(get("/test/business"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("글을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist())
                .andExpect(jsonPath("$.instance").doesNotExist())
                .andReturn();

        // then
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("내부 사정").doesNotContain("articleId");
    }

    @Test
    void 본문_검증_실패는_VALIDATION_ERROR와_fieldErrors를_돌려주고_입력값은_담지_않는다() throws Exception {
        // given
        String json = "{\"name\":\"  \"}";

        // when
        // then
        mockMvc.perform(post("/test/name").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.detail").value("입력값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("이름을 입력해 주세요."))
                .andExpect(jsonPath("$.fieldErrors[0].rejectedValue").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource(delimiterString = "|", textBlock = """
            POST | /test/type      | {"type":"UNKNOWN"} | type
            GET  | /test/items/abc |                    | id
            GET  | /test/required  |                    | q
            GET  | /test/size?size=0 |                  | size
            """)
    void 형식_불일치와_필수_누락과_파라미터_검증_실패는_해당_필드의_VALIDATION_ERROR다(
            String method, String url, String body, String expectedField) throws Exception {
        // given
        // when
        // then
        if (method.equals("POST")) {
            mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(expectedField));
        } else {
            mockMvc.perform(get(url))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(expectedField));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "page, abc",
            "type, ZZZ"
    })
    void 쿼리를_요청_객체로_받다_형식이_틀리면_내부_메시지와_입력값_없이_해당_필드의_VALIDATION_ERROR다(
            String field, String badValue) throws Exception {
        // given
        // when
        MvcResult result = mockMvc.perform(get("/test/search").param(field, badValue))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("값의 형식이 올바르지 않습니다."))
                .andReturn();

        // then
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(badValue).doesNotContain("Failed to convert");
    }

    @Test
    void 깨진_JSON과_지원하지_않는_형식은_INVALID_REQUEST이고_상태를_유지하며_내부_메시지가_없다() throws Exception {
        // given
        // when
        MvcResult broken = mockMvc.perform(post("/test/name").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist())
                .andReturn();
        MvcResult unsupported = mockMvc.perform(post("/test/name").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"))
                .andReturn();
        // Accept가 맞지 않는 406도 상태를 유지하고 problem+json으로 응답한다
        mockMvc.perform(get("/test/ok").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));

        // then
        assertThat(broken.getResponse().getContentAsString()).doesNotContain("JSON").doesNotContain("Unexpected");
        assertThat(unsupported.getResponse().getContentAsString()).doesNotContain("text/plain");
    }

    @Test
    void 없는_주소는_NOT_FOUND이고_틀린_요청_방식은_METHOD_NOT_ALLOWED이며_Allow_헤더가_유지된다() throws Exception {
        // given
        // when
        // then
        // 없는 API 주소로 본다. /api 밖의 확장자 없는 주소는 화면 주소라 index.html이 나간다(Task 105, SpaResourceConfig)
        // mockMvc.perform(get("/test/nothing"))
        mockMvc.perform(get("/api/nothing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").doesNotExist());
        mockMvc.perform(post("/test/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.errorCode").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void 예상_못한_예외는_500_INTERNAL_SERVER_ERROR이고_내부_메시지가_나가지_않으며_error_로그가_남는다(CapturedOutput output) throws Exception {
        // given
        // when
        MvcResult result = mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.errorCode").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.instance").doesNotExist())
                .andReturn();

        // then
        assertThat(result.getResponse().getContentAsString()).doesNotContain("비밀").doesNotContain("IllegalState");
        // 앞뒤 공백까지 봐야 INTERNAL_SERVER_ERROR 같은 코드 이름이 아니라 로그 심각도를 확인한다
        assertThat(output.getAll()).contains(" ERROR ").contains("IllegalStateException");
    }

    @Test
    void 보안_예외는_500으로_바꾸지_않고_보안_필터로_다시_던진다() throws Exception {
        // given
        // when
        try {
            mockMvc.perform(get("/test/denied"));
            fail("AccessDeniedException이 밖으로 던져져야 한다");
        } catch (ServletException e) {
            // then
            assertThat(e.getCause()).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void 응답이_이미_시작됐거나_클라이언트가_끊은_경우는_error_로그를_남기지_않는다(CapturedOutput output) throws Exception {
        // given
        // when
        mockMvc.perform(get("/test/committed")).andExpect(status().isOk());
        mockMvc.perform(get("/test/disconnected"));

        // then
        assertThat(output.getAll()).doesNotContain(" ERROR ");
    }

    @ParameterizedTest
    @CsvSource({
            "401, UNAUTHORIZED",
            "403, INVALID_REQUEST",
            "503, INTERNAL_SERVER_ERROR"
    })
    void error_경로로_넘어온_오류도_원래_상태를_유지한_같은_형식이다(int status, String errorCode) throws Exception {
        // given
        // when
        // then
        mockMvc.perform(get("/error")
                        .accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, status)
                        .requestAttr(RequestDispatcher.ERROR_MESSAGE, "내부 메시지 노출 금지"))
                .andExpect(status().is(status))
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.errorCode").value(errorCode))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.instance").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("내부 메시지"))));
    }
}

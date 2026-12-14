package com.laterbox.global.error;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.laterbox.global.common.CommonResponse;

/** 예외 처리기 테스트에서만 쓰는 컨트롤러. 운영 코드에 두지 않는다. */
@RestController
class ErrorTestController {

    enum Type { ARTICLE, NOTE }

    record NameRequest(@NotBlank(message = "이름을 입력해 주세요.") String name) {
    }

    record TypeRequest(Type type) {
    }

    record Item(String id) {
    }

    // 쿼리 값을 요청 객체로 받는 경우(글 목록 API 방식)
    record SearchQuery(Integer page, Type type) {
    }

    @GetMapping("/test/ok")
    CommonResponse<Item> ok() {
        return CommonResponse.of(new Item("a1"));
    }

    @GetMapping("/test/empty")
    CommonResponse<Void> empty() {
        return CommonResponse.empty();
    }

    @GetMapping("/test/business")
    void business() {
        throw new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "내부 사정: articleId=1 이 DB에 없음");
    }

    @GetMapping("/test/boom")
    void boom() {
        throw new IllegalStateException("내부 사정: 비밀 메시지");
    }

    @GetMapping("/test/denied")
    void denied() {
        throw new AccessDeniedException("권한 없음");
    }

    @PostMapping("/test/name")
    CommonResponse<Void> name(@Valid @RequestBody NameRequest request) {
        return CommonResponse.empty();
    }

    @PostMapping("/test/type")
    CommonResponse<Void> type(@RequestBody TypeRequest request) {
        return CommonResponse.empty();
    }

    @GetMapping("/test/items/{id}")
    CommonResponse<Void> item(@PathVariable Long id) {
        return CommonResponse.empty();
    }

    @GetMapping("/test/search")
    CommonResponse<Void> search(@ModelAttribute SearchQuery query) {
        return CommonResponse.empty();
    }

    @GetMapping("/test/required")
    CommonResponse<Void> required(@RequestParam String q) {
        return CommonResponse.empty();
    }

    @GetMapping("/test/size")
    CommonResponse<Void> size(@RequestParam @Min(value = 1, message = "1 이상이어야 합니다.") int size) {
        return CommonResponse.empty();
    }

    // 응답을 일부 내보낸 뒤 예외가 나는 경우
    @GetMapping("/test/committed")
    void committed(HttpServletResponse response) throws IOException {
        response.getWriter().write("partial");
        response.flushBuffer();
        throw new IllegalStateException("응답을 보낸 뒤 실패");
    }

    // 클라이언트가 연결을 끊은 경우
    @GetMapping("/test/disconnected")
    void disconnected() throws IOException {
        throw new ClientAbortException(new IOException("Broken pipe"));
    }
}

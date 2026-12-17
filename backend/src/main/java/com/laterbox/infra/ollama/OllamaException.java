package com.laterbox.infra.ollama;

/**
 * AI 호출 실패. 메시지는 로그와 last_error에 남으므로 프롬프트·본문·응답 내용을 넣지 않는다(SEC-08).
 */
public class OllamaException extends RuntimeException {

    private final OllamaError error; // 실패 이유(PRD 4.6 error_type)

    // 원인 예외는 일부러 담지 않는다. 원래 메시지에 응답 내용이 섞여 로그에 남을 수 있기 때문이다
    public OllamaException(OllamaError error, String message) {
        super(message);
        this.error = error;
    }

    public OllamaError getError() {
        return error;
    }
}

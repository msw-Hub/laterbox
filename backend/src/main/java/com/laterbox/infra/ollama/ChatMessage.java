package com.laterbox.infra.ollama;

/** 모델에 보내는 말 한 덩어리. role은 system(지시) 또는 user(처리할 글)다. */
public record ChatMessage(String role, String content) {
}

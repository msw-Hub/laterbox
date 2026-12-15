package com.laterbox.job.service;

/**
 * 작업 결과를 글에 저장하는 일. 본문 수집(4단계)과 AI 요약(5단계)이 각자 구현해 결과 반영에 넘긴다.
 * job 패키지가 article 코드를 부르지 않도록(backend.md 1절) 워커가 이 형태로 넘긴다.
 * 결과 반영과 같은 트랜잭션 안에서 불리므로 외부 요청·AI 호출을 하면 안 된다.
 */
@FunctionalInterface
public interface ResultWriter {

    /** 글에 결과를 저장한다. 번호표와 글 삭제 확인을 통과한 뒤에만 불린다. */
    void write(Long articleId);
}

-- 회로 차단 상태의 저장소 (docs/ERD.md, PRD 4.5, ROADMAP Task 069)
-- AI 호출이 타임아웃되면 요약을 멈추는 끝 시각을 남긴다. DB에 두어 서버를 다시 켜도 정지가 유지된다
CREATE TABLE circuit_breakers (
    name            varchar(50) NOT NULL, -- 차단 대상. 지금은 AI_SUMMARY 하나
    open_until      timestamptz NOT NULL, -- 이 시각까지 요약을 멈춤(이 시각부터는 다시 가져간다)
    last_error_type varchar(30),          -- 차단을 연 오류 유형
    updated_at      timestamptz NOT NULL,
    CONSTRAINT pk_circuit_breakers PRIMARY KEY (name)
);

-- 로그인 실패·가입 요청 횟수와 차단이 풀리는 시각 (docs/ERD.md, PRD SEC-02, SEC-10)
-- 다른 테이블과 잇지 않는다. 없는 아이디로도 실패가 생기기 때문이다
CREATE TABLE request_limits (
    limit_type        varchar(20)  NOT NULL,  -- LOGIN_ACCOUNT, LOGIN_IP, SIGNUP_IP
    limit_key         varchar(100) NOT NULL,  -- 입력한 아이디 또는 IP
    count             int          NOT NULL,  -- 이번 시간 구간의 횟수
    window_started_at timestamptz  NOT NULL,  -- 세기 시작한 시각
    blocked_until     timestamptz,            -- 차단이 풀리는 시각. 막히지 않았으면 NULL
    updated_at        timestamptz  NOT NULL,
    CONSTRAINT pk_request_limits PRIMARY KEY (limit_type, limit_key),
    CONSTRAINT ck_request_limits_type CHECK (limit_type IN ('LOGIN_ACCOUNT', 'LOGIN_IP', 'SIGNUP_IP'))
);

CREATE INDEX ix_request_limits_updated ON request_limits (updated_at);

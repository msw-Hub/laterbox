-- AI 요약과 태그의 저장소 (docs/ERD.md, PRD 6.3, ROADMAP Task 067). CASCADE는 쓰지 않는다

-- 1. AI 요약 3줄과 실행 기록. AI 요약이 끝난 글에만 행이 있다
CREATE TABLE article_summaries (
    article_id    bigint       NOT NULL,
    line1         text         NOT NULL,
    line2         text         NOT NULL,
    line3         text         NOT NULL,
    is_partial    boolean      NOT NULL, -- 본문 앞부분만 넣고 요약했는지
    model         varchar(100),          -- 사용한 모델
    prompt_tokens int,                   -- 입력 토큰 수
    output_tokens int,                   -- 출력 토큰 수
    duration_ms   bigint,                -- 처리 시간
    created_at    timestamptz  NOT NULL, -- 요약한 시각. 다시 요약하면 갱신한다
    CONSTRAINT pk_article_summaries PRIMARY KEY (article_id),
    CONSTRAINT fk_article_summaries_article FOREIGN KEY (article_id) REFERENCES articles (id),
    CONSTRAINT ck_article_summaries_prompt_tokens CHECK (prompt_tokens >= 0),
    CONSTRAINT ck_article_summaries_output_tokens CHECK (output_tokens >= 0),
    CONSTRAINT ck_article_summaries_duration_ms CHECK (duration_ms >= 0)
);

-- 2. AI 요약의 키워드(태그). 글마다 최대 5개, 이름은 최대 30자
CREATE TABLE article_tags (
    article_id bigint      NOT NULL,
    position   smallint    NOT NULL, -- 1부터 5
    name       varchar(30) NOT NULL,
    CONSTRAINT pk_article_tags PRIMARY KEY (article_id, position),
    CONSTRAINT fk_article_tags_article FOREIGN KEY (article_id) REFERENCES articles (id),
    CONSTRAINT ck_article_tags_position CHECK (position BETWEEN 1 AND 5),
    CONSTRAINT ck_article_tags_name CHECK (btrim(name) <> '')
);

-- 3. 한 글에 같은 태그가 두 번 저장되지 않게 한다(PRD 6.3)
CREATE UNIQUE INDEX ux_article_tags_article_name ON article_tags (article_id, name);

-- 4. 태그로 거르기
CREATE INDEX ix_article_tags_name ON article_tags (name, article_id);

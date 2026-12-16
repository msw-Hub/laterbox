-- 정제한 본문과 대체 요약 (docs/ERD.md, PRD FR-03·FR-04, ROADMAP Task 057)
-- 본문 수집이 끝난 글에만 행이 있다. 목록·읽음 표시·삭제가 최대 20만 자 본문을 읽지 않도록 articles와 나눈다
CREATE TABLE article_contents (
    article_id        bigint  PRIMARY KEY,  -- 글 하나에 본문 하나
    content_html      text    NOT NULL,     -- 정제한 본문(Safelist 통과분만)
    content_truncated boolean NOT NULL,     -- 길어서 잘렸는지
    fallback_summary  text,                 -- 대체 요약(일반 텍스트). 없으면 NULL이고 종류는 articles.fallback_type
    CONSTRAINT fk_article_contents_article FOREIGN KEY (article_id) REFERENCES articles (id)
);

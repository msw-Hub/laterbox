-- 본문이 어디서 왔는지(docs/ERD.md, PRD FR-18, Task 111). 이미 있는 본문은 모두 자동 수집이다.
-- 기본값을 남겨 둔다: 값을 넣지 않는 INSERT가 자동 수집으로 저장되게 하기 위해서다(직접 넣은 본문만 MANUAL을 명시한다)
ALTER TABLE article_contents ADD COLUMN content_source varchar(10) NOT NULL DEFAULT 'AUTO'; -- AUTO(자동 수집), MANUAL(직접 넣은 본문)
ALTER TABLE article_contents ADD CONSTRAINT ck_article_contents_source CHECK (content_source IN ('AUTO', 'MANUAL'));

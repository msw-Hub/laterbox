-- AI 요약을 3줄 고정에서 3~5문장으로 늘린다 (PRD FR-05, 6.3, 결정 2026-12-18)
ALTER TABLE article_summaries
    ADD COLUMN line4 text,
    ADD COLUMN line5 text,
    ADD CONSTRAINT ck_article_summaries_line_order CHECK (line5 IS NULL OR line4 IS NOT NULL);

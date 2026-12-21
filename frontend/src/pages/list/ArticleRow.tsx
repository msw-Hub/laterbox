import { Link, useFetcher } from 'react-router'
import type { ArticleSummary } from '../../api/types'
import { articleStatusLabels } from '../../lib/articleStatus'
import type { StatusLabel } from '../../lib/articleStatus'
import { formatDate } from '../../lib/format'
import type { ListActionResult } from './listData'

const MAX_VISIBLE_TAGS = 3 // 항목 3행에 보이는 태그 수. 나머지는 +N으로 줄인다(SCREENS 4.1)

interface ArticleRowProps {
  article: ArticleSummary
  canChange: boolean // 관리자·회원만 읽음을 바꿀 수 있다(데모는 글자로만 표시). 차단은 서버가 한다
  activeTag: string
  onToggleTag: (tag: string) => void
  onReadToggle: () => void // 토글 직후 포커스를 되돌릴 자리를 기억하게 알린다
  tourSample?: boolean // 데모 안내 투어에서 눌러 보게 할 예시 글. 제목이 깜박이고, 누르면 읽기 화면에서 투어가 이어진다(Task 109)
}

/** 상태 글자 하나. 진행·대기·실패는 배지, 끝난 상태는 조용한 글자. */
function StatusText({ status }: { status: StatusLabel }) {
  const className = status.tone === 'quiet' ? 'status-quiet' : `status-pill status-pill--${status.tone}`
  return <span className={className}>{status.label}</span>
}

/** 목록의 글 한 줄: 제목, 읽음 표시, 출처·저장일·상태, 태그. 요약과 사용자 입력은 글자로만 그린다(PRD 5.3). */
export function ArticleRow({ article, canChange, activeTag, onToggleTag, onReadToggle, tourSample = false }: ArticleRowProps) {
  const fetcher = useFetcher<ListActionResult>()
  // 저장이 끝나기 전에도 누른 값으로 먼저 보여 준다(끝나면 loader 결과로 바뀐다)
  const isRead = fetcher.formData ? fetcher.formData.get('isRead') === 'true' : article.isRead
  const readLabel = isRead ? '읽음' : '안 읽음'
  const title = article.title ?? article.originalUrl // 수집 전·실패로 제목이 없으면 원래 URL을 보인다
  const hiddenTags = article.tags.length - MAX_VISIBLE_TAGS

  return (
    <li
      className={isRead ? 'article-row article-row--read' : 'article-row'}
      data-article-id={article.id}
      data-tour={tourSample ? 'sample-article' : undefined}
    >
      <div className="article-row-head">
        <h2 className="article-title">
          {tourSample ? (
            <Link className="tour-interactive-target tour-pulse-title" to={`/articles/${article.id}?tour=7-summary`}>{title}</Link>
          ) : (
            <Link to={`/articles/${article.id}`}>{title}</Link>
          )}
        </h2>
        {canChange ? (
          <fetcher.Form method="post" onSubmit={onReadToggle}>
            <input type="hidden" name="articleId" value={article.id} />
            <input type="hidden" name="isRead" value={String(!isRead)} />
            <button
              type="submit"
              className="read-toggle"
              aria-pressed={isRead}
              aria-label={`${title} — ${readLabel}`}
              data-read-toggle
            >
              <span className="read-toggle-box" aria-hidden="true">{isRead ? '✓' : ''}</span>
              {readLabel}
            </button>
          </fetcher.Form>
        ) : (
          <span className="read-status-text">{readLabel}</span>
        )}
      </div>

      <div className="article-row-meta">
        <span className="meta-source">{article.source}</span>
        <span className="meta-date">{formatDate(article.savedAt)}</span>
        <span className="status-group">
          {articleStatusLabels(article).map((status) => (
            <StatusText key={status.label} status={status} />
          ))}
        </span>
      </div>

      {fetcher.data?.message && (
        <p className="form-error" role="alert">{fetcher.data.message}</p>
      )}

      {article.tags.length > 0 && (
        <div className="tag-list">
          {article.tags.slice(0, MAX_VISIBLE_TAGS).map((tag) => (
            <button
              key={tag}
              type="button"
              className="tag-chip"
              aria-pressed={activeTag.toLowerCase() === tag.toLowerCase()}
              onClick={() => onToggleTag(tag)}
            >
              #{tag}
            </button>
          ))}
          {hiddenTags > 0 && <span className="tag-more">+{hiddenTags}</span>}
        </div>
      )}
    </li>
  )
}

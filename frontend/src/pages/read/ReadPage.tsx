import { useRef, useState } from 'react'
import { Link, useFetcher, useLoaderData, useNavigate, useRevalidator, useSearchParams } from 'react-router'
import type { ArticleDetail } from '../../api/types'
import { DemoTour } from '../../components/DemoTour'
import { SiteHeader } from '../../components/SiteHeader'
import { findTourScene, markTourSeen } from '../../lib/demoTour'
import type { TourSceneId } from '../../lib/demoTour'
import { formatDate } from '../../lib/format'
import { buildSummaryView } from '../../lib/readSummary'
import { useCurrentUser } from '../../lib/useCurrentUser'
import { DeleteConfirmBox } from './DeleteConfirmBox'
import { ManualContentBox } from './ManualContentBox'
import type { ReadActionResult, ReadLoaderData } from './readData'

const AI_LOCK_MESSAGE = '해당 글은 AI가 작업 중에 있어 수정이 불가능합니다.'

/** 원문 주소가 http(s)일 때만 링크로 만든다. 저장 때 서버가 이미 막지만, 화면에서도 다른 스킴은 글자로만 둔다. */
function isHttpUrl(url: string): boolean {
  return /^https?:\/\//i.test(url)
}

/** 읽기 화면(시안 read.html). 요약과 사용자 입력은 글자로만 그리고, 정제된 본문(contentHtml)만 HTML로 넣는다(PRD 5.3). */
export function ReadPage() {
  const user = useCurrentUser()
  const loaderData = useLoaderData() as ReadLoaderData
  const revalidator = useRevalidator()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  // 데모 안내 투어의 7·8단계(FR-16). 목록에서 예시 글을 누르면 tour 값을 달고 온다
  const requestedScene = user.role === 'DEMO' && loaderData.status === 'ok' ? findTourScene(searchParams.get('tour')) : null
  const tourScene = requestedScene?.page === 'read' ? requestedScene : null // 이 화면의 장면(7·8단계)만 받는다

  /** 투어의 다른 장면으로 간다. 목록 화면의 장면이면 목록으로 돌아간다. */
  function goTour(id: TourSceneId) {
    if (findTourScene(id)?.page === 'list') {
      navigate(`/?tour=${id}`)
      return
    }
    setSearchParams({ tour: id }, { replace: true })
  }

  /** 건너뛰면 이 글에 그대로 머문다. 다시 자동으로 띄우지 않는다. */
  function skipTour() {
    markTourSeen()
    setSearchParams({}, { replace: true })
    // 카드가 사라지면 포커스가 body로 빠지므로 글 제목으로 옮긴다
    document.getElementById('article-title')?.focus()
  }

  /** "시작하기"는 글 목록으로 보낸다. */
  function finishTour() {
    markTourSeen()
    navigate('/')
  }

  let content
  if (loaderData.status === 'notFound') {
    content = (
      <section className="state-panel" role="alert">
        <h1 className="state-panel-title">글을 찾을 수 없습니다</h1>
        <p className="state-panel-desc">삭제되었거나 볼 수 없는 글입니다.</p>
        <Link className="btn" to="/">목록으로 돌아가기</Link>
      </section>
    )
  } else if (loaderData.status === 'error') {
    content = (
      <section className="state-panel" role="alert">
        <h1 className="state-panel-title">글을 불러오지 못했습니다</h1>
        <p className="state-panel-desc">일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.</p>
        <div className="notice-actions" style={{ justifyContent: 'center' }}>
          <button type="button" className="btn" disabled={revalidator.state !== 'idle'} onClick={() => revalidator.revalidate()}>
            다시 시도
          </button>
          <Link className="btn" to="/">목록으로 돌아가기</Link>
        </div>
      </section>
    )
  } else {
    // 글이 바뀌면 화면 부품을 새로 만들어 앞 글의 읽음 실패 안내가 남지 않게 한다
    content = <ArticleView key={loaderData.article.id} article={loaderData.article} canChange={user.role !== 'DEMO'} />
  }

  return (
    <>
      <SiteHeader user={user} current="read" />
      <main id="main-content" className="page-main page-main--reading">
        {content}
      </main>
      {tourScene && <DemoTour scene={tourScene} onGo={goTour} onSkip={skipTour} onFinish={finishTour} />}
    </>
  )
}

interface ArticleViewProps {
  article: ArticleDetail
  canChange: boolean // 관리자·회원만 읽음을 바꿀 수 있다(데모는 글자로만 표시). 차단은 서버가 한다
}

/** 글 한 건: 위쪽 줄(읽음·삭제), 머리말, 요약 상자, 정제 본문. */
function ArticleView({ article, canChange }: ArticleViewProps) {
  const fetcher = useFetcher<ReadActionResult>()
  // 저장이 끝나기 전에도 누른 값으로 먼저 보여 준다(끝나면 loader 결과로 바뀐다)
  const isRead = fetcher.formData ? fetcher.formData.get('isRead') === 'true' : article.isRead
  const readLabel = isRead ? '읽음' : '안 읽음'
  const title = article.title ?? article.originalUrl // 수집 전·실패로 제목이 없으면 원래 URL을 보인다
  const summary = buildSummaryView(article)
  const aiLocked = article.summaryStatus === 'PROCESSING'
  const [manualOpen, setManualOpen] = useState(false)
  const openerRef = useRef<HTMLElement | null>(null) // 상자를 연 버튼(닫을 때 포커스를 돌려준다)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const deleteButtonRef = useRef<HTMLButtonElement>(null)

  function closeDeleteBox() {
    setDeleteOpen(false)
    // 상자가 사라진 뒤에 포커스를 돌려줘야 하므로 다음 그리기 때 옮긴다
    requestAnimationFrame(() => deleteButtonRef.current?.focus())
  }

  function openManualBox(opener: HTMLElement) {
    openerRef.current = opener
    setManualOpen(true)
  }

  function closeManualBox() {
    setManualOpen(false)
    // 저장 성공으로 버튼이 사라졌으면(수집 실패 → 완료) 글 제목으로 포커스를 옮긴다(body로 빠지지 않게)
    if (openerRef.current?.isConnected) openerRef.current.focus()
    else document.getElementById('article-title')?.focus()
  }

  return (
    <>
      <div className="reading-topbar">
        <Link to="/">목록으로 돌아가기</Link>
        <div className="reading-topbar-actions">
          {canChange ? (
            <>
              <fetcher.Form method="post">
                <input type="hidden" name="isRead" value={String(!isRead)} />
                <button type="submit" className="read-toggle" aria-pressed={isRead} aria-label={`${title} — ${readLabel}`}>
                  <span className="read-toggle-box" aria-hidden="true">{isRead ? '✓' : ''}</span>
                  <span>{readLabel}</span>
                </button>
              </fetcher.Form>
              <button
                ref={deleteButtonRef}
                type="button"
                className="btn btn-danger"
                aria-expanded={deleteOpen}
                onClick={() => setDeleteOpen(true)}
              >
                삭제
              </button>
            </>
          ) : (
            <span className="read-status-text">{readLabel}</span>
          )}
        </div>
      </div>

      {canChange && deleteOpen && <DeleteConfirmBox onCancel={closeDeleteBox} />}

      {fetcher.data?.message && (
        <div className="notice notice--error" role="alert"><p>{fetcher.data.message}</p></div>
      )}

      <article aria-labelledby="article-title">
        <header className="reading-header">
          <h1 id="article-title" className="reading-title" tabIndex={-1}>{title}</h1>
          <div className="reading-meta">
            <span>{article.source}</span>
            {article.author && <span>작성: {article.author}</span>}
            <span>저장: {formatDate(article.savedAt)}</span>
            {article.contentSource === 'MANUAL' && <span>직접 넣은 본문</span>}
          </div>
          <div className="reading-origin">
            원문:{' '}
            {isHttpUrl(article.originalUrl) ? (
              <a href={article.originalUrl} target="_blank" rel="noopener noreferrer">{article.originalUrl}</a>
            ) : (
              article.originalUrl
            )}
          </div>
        </header>

        {summary && (
          <section
            className={summary.tone === 'default' ? 'summary-box' : `summary-box summary-box--${summary.tone}`}
            aria-labelledby="summary-heading"
            data-tour="summary-box"
          >
            <div className="summary-header">
              <h2 id="summary-heading" className="summary-heading">요약</h2>
              <div className="summary-tags-meta">
                <span>{summary.typeLabel}</span>
                {summary.badge && (
                  <span className={`status-pill status-pill--${summary.badge.tone}`}>{summary.badge.label}</span>
                )}
              </div>
            </div>
            {summary.lines.length > 0 && (
              <ul className="summary-list">
                {summary.lines.map((line, index) => <li key={index}>{line}</li>)}
              </ul>
            )}
            {summary.text && <p className="summary-text">{summary.text}</p>}
            {summary.tags.length > 0 && (
              <div className="summary-keywords">
                <span className="summary-keywords-label">AI 태그</span>
                {summary.tags.map((tag) => (
                  <Link key={tag} className="tag-chip" to={`/?tag=${encodeURIComponent(tag)}`}>#{tag}</Link>
                ))}
              </div>
            )}
            {summary.note && <p className="summary-note">{summary.note}</p>}
          </section>
        )}

        <div className="article-body">
          {article.extractStatus === 'PENDING' || article.extractStatus === 'PROCESSING' ? (
            <div className="notice notice--info">
              <div className="notice-head">
                <span className="status-pill status-pill--active">본문 수집 중</span>
                <strong>본문을 수집하고 있습니다</strong>
              </div>
              <p>수집이 끝나면 정제된 본문과 대체 요약이 먼저 표시되고, 이후 AI 요약이 차례로 채워집니다. 지금 바로 보려면 위 원문 링크를 열어 주세요.</p>
            </div>
          ) : article.extractStatus === 'FAILED' ? (
            <div className="notice notice--error">
              <div className="notice-head">
                <span className="status-pill status-pill--error">수집 실패</span>
                <strong>본문을 수집하지 못했습니다</strong>
              </div>
              <p>정적 HTML에서 본문을 찾을 수 없거나 페이지 응답을 읽지 못해 본문과 요약을 만들 수 없습니다. 위 원문 링크에서 본문을 복사해 ‘본문 직접 넣기’로 넣으면 본문과 요약을 만들 수 있습니다.</p>
              {canChange && (
                <div className="notice-actions">
                  <button type="button" className="btn btn-primary" onClick={(event) => openManualBox(event.currentTarget)}>
                    본문 직접 넣기
                  </button>
                </div>
              )}
            </div>
          ) : (
            // contentHtml은 서버가 Jsoup Safelist로 정제한 결과만 온다(PRD 5.3). 요약·제목 등 다른 값은 절대 여기에 넣지 않는다
            article.contentHtml && <div dangerouslySetInnerHTML={{ __html: article.contentHtml }} />
          )}
        </div>

        {article.contentTruncated && (
          <div className="notice notice--warn">
            <p>본문이 길어 앞부분 일부만 저장했습니다. 전체 내용은 위 원문 링크에서 확인할 수 있습니다.</p>
          </div>
        )}

        {/* 본문 다시 넣기 링크: 수집이 끝난 글에서 관리자·회원에게만. AI가 요약하는 중이면 잠근다(서버도 409로 막는다). 요약 대기는 잠그지 않는다 */}
        {canChange && article.extractStatus === 'COMPLETED' && (
          <p className="form-help" title={aiLocked ? AI_LOCK_MESSAGE : undefined}>
            본문이 원문과 다른가요?{' '}
            <button
              type="button"
              className="btn btn-link"
              disabled={aiLocked}
              aria-describedby={aiLocked ? 'manual-lock-note' : undefined}
              onClick={(event) => openManualBox(event.currentTarget)}
            >
              본문 다시 넣기
            </button>
            {/* 마우스 없는 환경(휴대폰·키보드)에서도 보이도록 같은 문장을 글자로도 둔다 */}
            {aiLocked && <span id="manual-lock-note">{AI_LOCK_MESSAGE}</span>}
          </p>
        )}

        {canChange && manualOpen && (
          <ManualContentBox hasContent={article.extractStatus === 'COMPLETED'} onClose={closeManualBox} />
        )}
      </article>
    </>
  )
}

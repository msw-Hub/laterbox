import { useCallback, useEffect, useRef, useState } from 'react'
import { Form, Link, useLoaderData, useNavigate, useNavigation, useRevalidator, useSearchParams } from 'react-router'
import type { ReadStatus } from '../../api/types'
import { DemoTour } from '../../components/DemoTour'
import { SiteHeader } from '../../components/SiteHeader'
import { findTourScene, hasSeenTour, markTourSeen } from '../../lib/demoTour'
import type { TourSceneId } from '../../lib/demoTour'
import { useCurrentUser } from '../../lib/useCurrentUser'
import { ArticleRow } from './ArticleRow'
import type { ListLoaderData } from './listData'
import { buildListSearch, describeCondition, hasListCondition, listUrl, parseListQuery } from './listQuery'
import { SaveDialog } from './SaveDialog'

const READ_FILTERS: { value: ReadStatus; label: string }[] = [
  { value: 'ALL', label: '전체' },
  { value: 'UNREAD', label: '안 읽음' },
  { value: 'READ', label: '읽음' },
]

/** 목록 화면(시안 list.html). 검색어·읽음 필터·태그·쪽은 주소 쿼리에 두고, 글 목록은 loader 결과를 그대로 그린다. */
export function ListPage() {
  const user = useCurrentUser()
  const loaderData = useLoaderData() as ListLoaderData
  const navigation = useNavigation()
  const revalidator = useRevalidator()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  // 읽기 화면의 "+ 글 저장"은 /?save=1로, 빠른 저장(/save?url=…)은 /?save=1&url=…로 와서 저장 창을 바로 연다.
  // 데모는 열 수 없고 대신 안내를 보인다(SCREENS 1.1, Task 107). 처음 연 순간의 값만 쓰므로 useState 초기값으로 읽는다
  const [saveOpen, setSaveOpen] = useState(user.role !== 'DEMO' && searchParams.has('save'))
  const [initialSaveUrl, setInitialSaveUrl] = useState(
    searchParams.has('save') ? (searchParams.get('url') ?? '') : '',
  ) // 빠른 저장으로 받은 주소. 저장 창을 여는 주소(save)에 함께 왔을 때만 입력칸 초기값으로 쓰고, 창을 닫으면 비운다
  const [demoSaveNotice, setDemoSaveNotice] = useState(user.role === 'DEMO' && searchParams.has('save'))
  const [acceptedNotice, setAcceptedNotice] = useState(false) // 저장 요청이 접수된 뒤 목록 위쪽에 보이는 안내
  const deleted = searchParams.has('deleted') // 읽기 화면에서 글을 삭제하고 넘어왔다
  const deletedRef = useRef<HTMLDivElement>(null)

  const query = parseListQuery(searchParams)
  const hasCondition = hasListCondition(query)
  const canChange = user.role !== 'DEMO'
  // 검색·필터·쪽을 바꿔 새 목록을 기다리는 동안은 자리 표시 줄을 보인다. 읽음 바꾸기(fetcher)는 여기에 해당하지 않는다
  const isLoading = navigation.state === 'loading' && navigation.location.pathname === '/'

  // 데모 안내 투어(FR-16). 지금 장면은 주소의 tour 값에 둔다(화면을 옮겨도 이어지게). 처음 온 데모에게는 값이 없어도 1단계를 띄운다
  const isDemo = user.role === 'DEMO'
  const hasList = !isLoading && loaderData.status === 'ok' && loaderData.list.items.length > 0
  // 이 화면의 장면만 받는다(1~7단계). 8단계는 예시 글이 없을 때 목록에서 마무리하는 경우다
  let tourScene = isDemo ? findTourScene(searchParams.get('tour')) : null
  if (tourScene && tourScene.page !== 'list' && tourScene.id !== '8') tourScene = null
  if (!tourScene && isDemo && hasList && !demoSaveNotice && !hasSeenTour()) tourScene = findTourScene('1')
  // 투어에서 눌러 보게 할 예시 글: AI 요약이 끝난 글 가운데 안 읽은 글을 먼저 고른다(읽은 글은 제목이 흐리게 보인다)
  const summarized = loaderData.status === 'ok'
    ? loaderData.list.items.filter((item) => item.summaryStatus === 'COMPLETED' && item.summaryType === 'AI')
    : []
  const sampleArticle = summarized.find((item) => !item.isRead) ?? summarized[0]

  /** 투어의 다른 장면으로 간다. 읽기 화면의 장면이면 예시 글을 연다(예시 글이 없으면 마지막 장면으로). */
  function goTour(id: TourSceneId) {
    if (id === '7-summary') {
      if (sampleArticle) {
        navigate(`/articles/${sampleArticle.id}?tour=7-summary`)
        return
      }
      id = '8'
    }
    const next = new URLSearchParams(searchParams)
    next.set('tour', id)
    setSearchParams(next, { replace: true })
  }

  /** 투어를 닫고 이 브라우저에서는 다시 자동으로 띄우지 않는다. */
  function endTour() {
    markTourSeen()
    const next = new URLSearchParams(searchParams)
    next.delete('tour')
    setSearchParams(next, { replace: true })
    // 카드가 사라지면 포커스가 body로 빠지므로 검색칸으로 옮긴다(자동으로 뜬 투어는 돌아갈 자리가 없다)
    document.getElementById('search-query')?.focus()
  }

  // 읽음을 바꾼 글의 자리. 필터 때문에 줄이 사라지면 다음 글 → 이전 글 → 조건 지우기 순으로 포커스를 옮긴다(SCREENS 4.3)
  const listRef = useRef<HTMLUListElement>(null)
  const resetRef = useRef<HTMLAnchorElement>(null)
  const toggledRef = useRef<{ id: string; index: number } | null>(null)

  // 목록이 다시 그려진 뒤에 포커스를 옮긴다(브라우저 포커스는 effect에서 다룬다)
  useEffect(() => {
    const toggled = toggledRef.current
    if (!toggled || navigation.state !== 'idle') return
    toggledRef.current = null
    const buttons = listRef.current?.querySelectorAll<HTMLButtonElement>('[data-read-toggle]')
    const sameRow = listRef.current?.querySelector<HTMLButtonElement>(`[data-article-id="${toggled.id}"] [data-read-toggle]`)
    if (sameRow) return // 같은 줄이 남아 있으면 버튼이 그대로라 포커스도 유지된다
    if (buttons && buttons.length > 0) buttons[Math.min(toggled.index, buttons.length - 1)].focus()
    else resetRef.current?.focus()
  }, [loaderData, navigation.state])

  // 저장 창을 연 뒤 주소의 save·url을 지운다. 남겨 두면 새로고침·뒤로 가기 때 저장 창이 다시 열린다
  useEffect(() => {
    if (!searchParams.has('save') && !searchParams.has('url')) return
    const next = new URLSearchParams(searchParams)
    next.delete('save')
    next.delete('url')
    setSearchParams(next, { replace: true })
  }, [searchParams, setSearchParams])

  // 삭제 뒤 이 화면으로 오면 포커스가 사라지지 않도록 삭제 안내로 옮긴다(브라우저 기능)
  useEffect(() => {
    if (deleted) deletedRef.current?.focus()
  }, [deleted])

  // 저장이 접수되면 창을 닫고 안내를 보인다
  const handleAccepted = useCallback(() => {
    setSaveOpen(false)
    setInitialSaveUrl('')
    setAcceptedNotice(true)
  }, [])

  /** 삭제 안내를 닫는다. 주소의 deleted 표시도 지워 새로고침해도 다시 뜨지 않게 한다. */
  function closeDeletedNotice() {
    const next = new URLSearchParams(searchParams)
    next.delete('deleted')
    setSearchParams(next, { replace: true })
    // 포커스를 받던 안내가 사라지므로 검색칸으로 옮긴다(body로 빠지지 않게)
    document.getElementById('search-query')?.focus()
  }

  /** 조건을 바꿔 첫 쪽부터 다시 본다. */
  function changeQuery(next: Partial<typeof query>) {
    setSearchParams(buildListSearch({ ...query, page: 1, ...next }))
  }

  // 결과 화면을 고른다
  let body
  if (isLoading) {
    body = (
      <section aria-label="목록 불러오는 중" aria-busy="true">
        <p className="sr-only">글 목록을 불러오는 중입니다.</p>
        {[0, 1, 2, 3].map((index) => (
          <div className="loading-row" key={index}>
            <div className="loading-bar loading-bar--title"></div>
            <div className="loading-bar loading-bar--meta"></div>
          </div>
        ))}
      </section>
    )
  } else if (loaderData.status === 'error') {
    body = (
      <section className="state-panel" role="alert">
        <h2 className="state-panel-title">목록을 불러오지 못했습니다</h2>
        <p className="state-panel-desc">일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.</p>
        <button type="button" className="btn" disabled={revalidator.state !== 'idle'} onClick={() => revalidator.revalidate()}>
          다시 시도
        </button>
      </section>
    )
  } else if (loaderData.list.items.length === 0 && !hasCondition) {
    body = (
      <section className="state-panel">
        <h2 className="state-panel-title">저장한 글이 아직 없습니다</h2>
        <p className="state-panel-desc">읽고 싶은 기술 글 주소를 저장하면 본문과 요약을 정리해 둡니다.</p>
        {canChange && (
          <button type="button" className="btn btn-primary" onClick={() => setSaveOpen(true)}>첫 글 저장하기</button>
        )}
      </section>
    )
  } else if (loaderData.list.items.length === 0) {
    body = (
      <section className="state-panel">
        <h2 className="state-panel-title">조건에 맞는 글이 없습니다</h2>
        <p className="state-panel-desc">{describeCondition(query)}</p>
        <Link ref={resetRef} className="btn" to="/">조건 지우기</Link>
      </section>
    )
  } else {
    const { list } = loaderData
    body = (
      <section aria-label="글 목록">
        <ul className="article-list" ref={listRef} data-tour="article-list">
          {list.items.map((article, index) => (
            <ArticleRow
              key={article.id}
              article={article}
              canChange={canChange}
              activeTag={query.tag}
              onToggleTag={(tag) => changeQuery({ tag: query.tag.toLowerCase() === tag.toLowerCase() ? '' : tag })}
              onReadToggle={() => { toggledRef.current = { id: String(article.id), index } }}
              tourSample={tourScene?.id === '7-click' && article.id === sampleArticle?.id}
            />
          ))}
        </ul>

        <nav className="pagination" aria-label="페이지 이동">
          <span>{list.page + 1} / {Math.max(1, list.totalPages)} 페이지 (페이지당 {list.size}개)</span>
          <div className="pagination-controls">
            {list.hasPrevious
              ? <Link className="btn" to={listUrl({ ...query, page: query.page - 1 })}>이전</Link>
              : <button type="button" className="btn" disabled>이전</button>}
            {list.hasNext
              ? <Link className="btn" to={listUrl({ ...query, page: query.page + 1 })}>다음</Link>
              : <button type="button" className="btn" disabled>다음</button>}
          </div>
        </nav>
      </section>
    )
  }

  // 상단 건수 문구
  let countText: string
  if (isLoading) countText = '불러오는 중...'
  else if (loaderData.status === 'error') countText = '목록을 불러오지 못함'
  else if (hasCondition) countText = `조건에 맞는 글 ${loaderData.list.totalElements}개 / 전체 ${loaderData.list.unfilteredTotalElements}개`
  else countText = `총 ${loaderData.list.totalElements}개의 글`

  return (
    <>
      <SiteHeader
        user={user}
        current="list"
        tourSaveButton={tourScene?.id === '2-btn'}
        onOpenSave={tourScene?.id === '2-btn' ? () => goTour('2-modal') : () => setSaveOpen(true)}
      />
      <main id="main-content" className="page-main">
        <h1 className="sr-only">저장한 글 목록</h1>

        {acceptedNotice && (
          <div className="notice notice--info" role="status">
            <div className="notice-row">
              <p>저장 요청이 접수되었습니다. 목록 맨 위에 수집 대기 상태로 추가되었습니다.</p>
              <button type="button" className="btn btn-sm" onClick={() => setAcceptedNotice(false)}>닫기</button>
            </div>
          </div>
        )}
        {demoSaveNotice && (
          <div className="notice notice--info" role="status">
            <div className="notice-row">
              <p>데모 계정은 글을 저장할 수 없습니다. 회원가입 후 관리자 승인을 받으면 저장할 수 있습니다.</p>
              <button type="button" className="btn btn-sm" onClick={() => setDemoSaveNotice(false)}>닫기</button>
            </div>
          </div>
        )}
        {deleted && (
          <div ref={deletedRef} className="notice notice--info" role="status" tabIndex={-1}>
            <div className="notice-row">
              <p>글을 삭제했습니다.</p>
              <button type="button" className="btn btn-sm" onClick={closeDeletedNotice}>닫기</button>
            </div>
          </div>
        )}

        <section className="list-controls" aria-label="검색과 필터" data-tour="list-controls">
          {/* 읽음·태그 조건을 유지한 채 검색어만 바꾸고 첫 쪽으로 간다 */}
          <Form className="search-form" role="search">
            <label className="sr-only" htmlFor="search-query">제목 또는 출처 검색</label>
            <input
              key={query.q}
              id="search-query"
              name="q"
              type="search"
              maxLength={100}
              className="search-input"
              placeholder="제목 또는 출처 검색 (최대 100자)"
              autoComplete="off"
              defaultValue={query.q}
            />
            {query.readStatus !== 'ALL' && <input type="hidden" name="readStatus" value={query.readStatus} />}
            {query.tag && <input type="hidden" name="tag" value={query.tag} />}
            <button type="submit" className="btn">검색</button>
            {query.q && (
              <Link className="btn btn-link" to={listUrl({ ...query, q: '', page: 1 })}>지우기</Link>
            )}
          </Form>

          <div className="filter-bar">
            <div className="read-filter-group" role="group" aria-label="읽음 상태 필터">
              {READ_FILTERS.map((filter) => (
                <button
                  key={filter.value}
                  type="button"
                  className="read-filter-btn"
                  aria-pressed={query.readStatus === filter.value}
                  onClick={() => changeQuery({ readStatus: filter.value })}
                >
                  {filter.label}
                </button>
              ))}
            </div>

            {query.tag && (
              <div className="active-tag-bar">
                <span>AI 태그: <strong>{query.tag}</strong></span>
                <button type="button" className="active-tag-clear" onClick={() => changeQuery({ tag: '' })}>해제</button>
              </div>
            )}
          </div>
        </section>

        <div className="list-meta-bar">
          <span>{countText}</span>
          <span>최신순</span>
        </div>

        {body}
      </main>

      {canChange && <SaveDialog open={saveOpen} initialUrl={initialSaveUrl} onClose={() => { setSaveOpen(false); setInitialSaveUrl('') }} onAccepted={handleAccepted} />}
      {isDemo && (
        <SaveDialog
          open={tourScene?.id === '2-modal' || tourScene?.id === '3'}
          initialUrl=""
          onClose={() => {}}
          onAccepted={() => {}}
          preview
          guideOpen={tourScene?.id === '3'}
        />
      )}
      {tourScene && <DemoTour scene={tourScene} onGo={goTour} onSkip={endTour} onFinish={endTour} />}
    </>
  )
}

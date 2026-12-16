import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { SiteHeader } from '../../components/SiteHeader'
import { useCurrentUser } from '../../lib/useCurrentUser'
import { SaveDialog } from './SaveDialog'

/** 목록 화면의 골격(시안 list.html). 글 목록, 검색, 읽음·태그 필터, 쪽 이동은 Task 078에서, 저장 창 동작은 Task 080에서 붙인다. */
export function ListPage() {
  const user = useCurrentUser()
  const [searchParams] = useSearchParams()
  // 읽기 화면의 "+ 글 저장"은 /?save=1로 와서 저장 창을 바로 연다. 데모는 열 수 없다(SCREENS 1.1)
  const [saveOpen, setSaveOpen] = useState(user.role !== 'DEMO' && searchParams.has('save'))

  return (
    <>
      <SiteHeader user={user} current="list" onOpenSave={() => setSaveOpen(true)} />
      <main id="main-content" className="page-main">
        <h1 className="sr-only">저장한 글 목록</h1>

        <section className="list-controls" aria-label="검색과 필터">
          <form className="search-form" role="search">
            <label className="sr-only" htmlFor="search-query">제목 또는 출처 검색</label>
            <input
              id="search-query"
              name="q"
              type="search"
              maxLength={100}
              className="search-input"
              placeholder="제목 또는 출처 검색 (최대 100자)"
              autoComplete="off"
            />
            <button type="submit" className="btn" disabled>검색</button>
          </form>

          <div className="filter-bar">
            <div className="read-filter-group" role="group" aria-label="읽음 상태 필터">
              <button type="button" className="read-filter-btn" aria-pressed="true" disabled>전체</button>
              <button type="button" className="read-filter-btn" aria-pressed="false" disabled>안 읽음</button>
              <button type="button" className="read-filter-btn" aria-pressed="false" disabled>읽음</button>
            </div>
          </div>
        </section>

        <div className="list-meta-bar">
          <span>최신순</span>
        </div>

        <section aria-label="글 목록">
          <ul className="article-list"></ul>
        </section>
      </main>

      {user.role !== 'DEMO' && <SaveDialog open={saveOpen} onClose={() => setSaveOpen(false)} />}
    </>
  )
}

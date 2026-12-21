import { Outlet, isRouteErrorResponse, useNavigation, useRouteError } from 'react-router'
import { ApiError } from '../api/client'
import { errorMessage } from '../lib/errorMessages'

/** 모든 화면 위에 건너뛰기 링크와 화면 이동 중 진행 막대를 두는 최상위 틀. */
export function RootLayout() {
  // 다음 화면의 데이터를 불러오는 동안에는 이전 화면이 남아 있으므로, 눌렸다는 표시를 막대로 보인다
  const isNavigating = useNavigation().state === 'loading'

  return (
    <>
      <a className="skip-link" href="#main-content">본문으로 건너뛰기</a>
      {isNavigating && <div className="nav-progress" role="progressbar" aria-label="화면을 불러오는 중" />}
      <Outlet />
    </>
  )
}

/** loader가 예상하지 못한 오류로 끝났을 때 보이는 화면. */
export function RootError() {
  const error = useRouteError()
  const message =
    error instanceof ApiError
      ? errorMessage(error)
      : isRouteErrorResponse(error) && error.status === 404
        ? '찾을 수 없는 주소입니다.'
        : '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.'
  return (
    <main id="main-content" className="page-main">
      <section className="state-panel" role="alert">
        <h1 className="state-panel-title">화면을 불러오지 못했습니다</h1>
        <p className="state-panel-desc">{message}</p>
        <a className="btn" href="/">처음으로</a>
      </section>
    </main>
  )
}

/** 처음 열 때 로그인 확인(loader)이 끝나기 전에 잠깐 보이는 화면. */
export function RootLoading() {
  return (
    <main id="main-content" className="page-main">
      <p role="status">불러오는 중입니다.</p>
    </main>
  )
}

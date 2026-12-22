import { createBrowserRouter, redirect } from 'react-router'
import type { LoaderFunctionArgs, ShouldRevalidateFunctionArgs } from 'react-router'
import { fetchCurrentUser } from './api/auth'
import { ensureCsrf } from './api/client'
import { logoutAction } from './components/logoutAction'
import { RootError, RootLayout, RootLoading } from './components/RootLayout'
import { AdminPage } from './pages/admin/AdminPage'
import { adminAction, adminLoader } from './pages/admin/adminData'
import { ListPage } from './pages/list/ListPage'
import { listAction, listLoader } from './pages/list/listData'
import { LoginPage } from './pages/login/LoginPage'
import { loginAction } from './pages/login/loginAction'
import { ReadPage } from './pages/read/ReadPage'
import { readAction, readLoader } from './pages/read/readData'
import { SaveRedirect } from './pages/save/SaveRedirect'
import { SignupPage } from './pages/signup/SignupPage'
import { loginPath } from './lib/safeNextPath'
import { savePath } from './lib/sharedUrl'
import { signupAction } from './pages/signup/signupAction'

// 로그인하지 않아도 볼 수 있는 화면
const PUBLIC_PATHS = ['/login', '/signup']

/** 최상위 loader: CSRF 토큰을 받고 /api/auth/me로 로그인 여부를 확인해 화면 접근을 정한다. */
async function rootLoader({ request }: LoaderFunctionArgs) {
  // 1. 앱을 처음 열 때 CSRF 토큰을 받는다(로그인·회원가입 화면 포함, API.md 2장)
  await ensureCsrf(request.signal)

  // 2. 로그인한 사용자를 확인한다. 로그인 전이면 null
  const user = await fetchCurrentUser(request.signal)

  // 3. 이미 로그인했으면 로그인·회원가입 화면 대신 목록으로 보낸다. 주소에 next가 있어도 따라가지 않는다:
  //    로그인한 사람은 정상 흐름에서 로그인 화면을 거치지 않으므로, 남이 보낸 /login?next=… 링크로 저장 창이 저절로 뜨는 일을 막는다(Task 107 결정)
  const url = new URL(request.url)
  const isPublicPath = PUBLIC_PATHS.includes(url.pathname)
  if (user && isPublicPath) throw redirect('/')
  // 4. 로그인 전이면 보호된 화면 대신 로그인으로 보내되, 로그인 뒤 돌아올 수 있게 지금 경로를 next로 붙인다(FR-17)
  //    빠른 저장은 저장할 주소만 남긴다. 공유로 온 긴 글을 그대로 붙이면 next 길이 상한에 걸려 주소를 잃는다(Task 113)
  if (!user && !isPublicPath) {
    const currentPath = url.pathname === '/save' ? savePath(url.searchParams) : url.pathname + url.search
    throw redirect(loginPath(currentPath, url.origin, false))
  }
  return { user }
}

/** 최상위 loader는 로그인·로그아웃 뒤와, 공개 화면(로그인·회원가입)과 보호된 화면 사이를 오갈 때만 다시 확인한다. 화면을 옮길 때마다 /me를 부르지 않기 위해서다(보호된 화면의 요청이 401을 받으면 client가 로그인 화면으로 보낸다). */
function shouldRevalidateRoot({ formMethod, formAction, currentUrl, nextUrl }: ShouldRevalidateFunctionArgs) {
  // 1. 로그인·로그아웃 요청 뒤에는 로그인 상태가 바뀌었다. 읽음 바꾸기 같은 다른 변경 요청 뒤에는 다시 확인하지 않는다
  if (formMethod !== undefined && formMethod !== 'GET') {
    const action = formAction?.split('?')[0]
    if (action === '/login' || action === '/logout') return true
  }
  // 2. 뒤로 가기로 경계를 넘으면(로그아웃 뒤 목록, 로그인 뒤 로그인 화면) 낡은 로그인 상태로 그리지 않게 다시 확인한다
  const wasPublic = PUBLIC_PATHS.includes(currentUrl.pathname)
  const willBePublic = PUBLIC_PATHS.includes(nextUrl.pathname)
  return wasPublic !== willBePublic
}

export const router = createBrowserRouter([
  {
    id: 'root',
    Component: RootLayout,
    ErrorBoundary: RootError,
    HydrateFallback: RootLoading,
    loader: rootLoader,
    shouldRevalidate: shouldRevalidateRoot,
    children: [
      { path: 'login', Component: LoginPage, action: loginAction },
      { path: 'signup', Component: SignupPage, action: signupAction },
      // 주소창에서 /logout을 GET으로 열면 빈 화면 대신 목록으로 보낸다(로그아웃은 POST로만 한다)
      { path: 'logout', action: logoutAction, loader: () => redirect('/'), Component: RootLoading },
      { index: true, Component: ListPage, loader: listLoader, action: listAction },
      { path: 'articles/:articleId', Component: ReadPage, loader: readLoader, action: readAction },
      { path: 'admin', Component: AdminPage, loader: adminLoader, action: adminAction },
      // 빠른 저장 주소(FR-17). 북마클릿·크롬 확장·안드로이드 공유(public/manifest.json)가 여는 고정 주소이고, 실제 저장 창은 목록 화면이 연다
      { path: 'save', Component: SaveRedirect },
    ],
  },
])

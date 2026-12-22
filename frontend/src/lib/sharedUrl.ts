// 빠른 저장으로 받은 값에서 저장할 주소를 고른다(FR-17, Task 113).
// 북마클릿과 크롬 확장은 url에 주소를 넣지만, 안드로이드 공유 메뉴에는 주소 칸이 없어
// 공유한 앱에 따라 text나 title에 "제목 https://…"처럼 섞여 온다. 고른 값은 저장 창의 입력칸에 채울 뿐이고 검사는 서버가 한다

// 글 속 http·https 주소. 공백과 꺾쇠·큰따옴표에서 끝난다
const URL_IN_TEXT = /https?:\/\/[^\s<>"]+/i

/** 받은 쿼리에서 저장할 주소를 찾는다. url → text → title 순서로 보고, 없으면 null. */
export function pickSharedUrl(params: URLSearchParams): string | null {
  // 1. url이 있으면 그대로 쓴다. 사용자가 저장 창에서 보고 고칠 수 있다
  const url = params.get('url')?.trim()
  if (url) return url

  // 2. 없으면 본문, 제목 순서로 글 속 첫 주소를 찾는다
  for (const name of ['text', 'title']) {
    const found = params.get(name)?.match(URL_IN_TEXT)
    if (found) return trimTail(found[0])
  }
  return null
}

/**
 * 빠른 저장으로 받은 쿼리를 주소만 남긴 /save 경로로 바꾼다. 예: "?title=제목&text=제목 https://a.com" → "/save?url=https%3A%2F%2Fa.com"
 * 로그인 뒤 돌아갈 경로(next)에는 길이 상한이 있어, 긴 공유 글을 그대로 붙이면 통째로 버려지고 주소까지 잃는다
 */
export function savePath(params: URLSearchParams): string {
  const url = pickSharedUrl(params)
  return url ? `/save?${new URLSearchParams({ url }).toString()}` : '/save'
}

// 주소 뒤에 붙은 문장 부호를 뗀다. 닫는 괄호는 주소 안에 여는 괄호가 없을 때만 뗀다(위키백과 주소는 괄호로 끝나기도 한다)
function trimTail(url: string): string {
  const tail = url.includes('(') ? /[.,!?;:'”’」』…]+$/ : /[.,!?;:'”’」』…)]+$/
  return url.replace(tail, '')
}

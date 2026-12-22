import { Navigate, useSearchParams } from 'react-router'
import { pickSharedUrl } from '../../lib/sharedUrl'

/**
 * /save?url=… 를 목록의 저장 창(/?save=1&url=…)으로 넘긴다. 안드로이드 공유로 오면 글 속에서 주소를 찾는다. 로그인 확인은 최상위 loader가 먼저 끝낸 뒤라 여기서는 넘기기만 한다.
 * loader가 아니라 화면에서 넘기는 이유: 같은 단계의 loader는 함께 실행되므로, 여기서 이동하면 최상위 loader의 로그인 화면 이동과 겹친다.
 * replace로 넘겨 뒤로 가기에 /save가 남지 않게 한다. 받은 url은 주소 쿼리 값으로만 옮긴다(HTML로 쓰지 않는다)
 */
export function SaveRedirect() {
  const [searchParams] = useSearchParams()
  const params = new URLSearchParams({ save: '1' })
  const target = pickSharedUrl(searchParams)
  if (target) params.set('url', target)
  return <Navigate to={`/?${params.toString()}`} replace />
}

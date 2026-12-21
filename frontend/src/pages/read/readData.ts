import { redirect } from 'react-router'
import type { ActionFunctionArgs, LoaderFunctionArgs } from 'react-router'
import { deleteArticle, fetchArticle, saveManualContent, setArticleRead } from '../../api/articles'
import { ApiError } from '../../api/client'
import type { ArticleDetail } from '../../api/types'
import { errorMessage } from '../../lib/errorMessages'

export type ReadLoaderData =
  | { status: 'ok'; article: ArticleDetail }
  | { status: 'notFound' } // 없는 글·삭제된 글·남의 글은 서버가 구분하지 않고 같은 404로 답한다(SEC-07)
  | { status: 'error' }

export interface ReadActionResult {
  message?: string // 읽음 바꾸기·본문 넣기 실패 안내. 성공이면 없다
  manualSaved?: boolean // 본문 직접 넣기가 성공했다(상자를 닫는 신호)
}

/** 본문 넣기 429는 SCREENS 6.3 문구에 서버가 준 한도 숫자를 넣는다. 나머지는 공통 문구를 쓴다. */
function manualErrorMessage(error: ApiError): string {
  if (error.errorCode === 'DAILY_SAVE_LIMIT_EXCEEDED') {
    return error.dailyLimit === undefined
      ? '오늘 저장할 수 있는 개수를 모두 사용했습니다.'
      : `오늘 저장할 수 있는 개수(${error.dailyLimit}개)를 모두 사용했습니다.`
  }
  return errorMessage(error)
}

/** 읽기 loader: 글 상세를 불러온다. 글을 여는 것만으로는 읽음이 바뀌지 않는다(API.md 9번). */
export async function readLoader({ params, request }: LoaderFunctionArgs): Promise<ReadLoaderData> {
  try {
    return { status: 'ok', article: await fetchArticle(String(params.articleId), request.signal) }
  } catch (error) {
    // 예상 가능한 API 오류는 화면 안의 안내로 보인다. 로그인 이동(redirect)과 취소는 그대로 던진다
    if (error instanceof ApiError) return { status: error.status === 404 ? 'notFound' : 'error' }
    throw error
  }
}

/** 읽기 action: 읽음 상태 바꾸기, 본문 직접 넣기(intent=manualContent), 삭제(intent=delete)를 서버에 보낸다. 성공하면 loader가 다시 불려 화면이 갱신된다. */
export async function readAction({ params, request }: ActionFunctionArgs): Promise<ReadActionResult> {
  const form = await request.formData()
  if (form.get('intent') === 'delete') {
    try {
      await deleteArticle(String(params.articleId))
    } catch (error) {
      if (error instanceof ApiError) return { message: errorMessage(error) }
      throw error
    }
    // 삭제된 글 주소에 남지 않도록 목록으로 보내고, 목록 위쪽에 안내를 보인다(SCREENS 6.3)
    throw redirect('/?deleted=1')
  }
  if (form.get('intent') === 'manualContent') {
    try {
      await saveManualContent(String(params.articleId), {
        text: String(form.get('text') ?? ''),
        html: form.get('html') ? String(form.get('html')) : undefined,
        title: form.get('title') ? String(form.get('title')) : undefined,
      })
      return { manualSaved: true }
    } catch (error) {
      if (error instanceof ApiError) return { message: manualErrorMessage(error) }
      throw error
    }
  }
  try {
    await setArticleRead(String(params.articleId), form.get('isRead') === 'true')
    return {}
  } catch (error) {
    if (error instanceof ApiError) return { message: errorMessage(error) }
    throw error
  }
}

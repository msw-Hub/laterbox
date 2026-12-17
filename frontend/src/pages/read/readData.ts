import type { ActionFunctionArgs, LoaderFunctionArgs } from 'react-router'
import { fetchArticle, setArticleRead } from '../../api/articles'
import { ApiError } from '../../api/client'
import type { ArticleDetail } from '../../api/types'
import { errorMessage } from '../../lib/errorMessages'

export type ReadLoaderData =
  | { status: 'ok'; article: ArticleDetail }
  | { status: 'notFound' } // 없는 글·삭제된 글·남의 글은 서버가 구분하지 않고 같은 404로 답한다(SEC-07)
  | { status: 'error' }

export interface ReadActionResult {
  message?: string // 읽음 바꾸기 실패 안내. 성공이면 없다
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

/** 읽기 action: 버튼으로 누른 읽음 상태만 서버에 보낸다. 성공하면 loader가 다시 불려 화면이 갱신된다. */
export async function readAction({ params, request }: ActionFunctionArgs): Promise<ReadActionResult> {
  const form = await request.formData()
  try {
    await setArticleRead(String(params.articleId), form.get('isRead') === 'true')
    return {}
  } catch (error) {
    if (error instanceof ApiError) return { message: errorMessage(error) }
    throw error
  }
}

import { redirect } from 'react-router'
import type { ActionFunctionArgs, LoaderFunctionArgs } from 'react-router'
import { fetchArticles, saveArticle, setArticleRead } from '../../api/articles'
import { ApiError } from '../../api/client'
import type { ArticleListData } from '../../api/types'
import { errorMessage } from '../../lib/errorMessages'
import { saveErrorView } from '../../lib/saveMessages'
import type { SaveErrorView } from '../../lib/saveMessages'
import { listUrl, parseListQuery } from './listQuery'

export type ListLoaderData = { status: 'ok'; list: ArticleListData } | { status: 'error' }

export interface ListActionResult {
  articleId?: string
  message?: string // 읽음 바꾸기 실패 안내. 성공이면 없다
  saved?: { kind: 'accepted' | 'duplicate'; articleId: number } // 저장 성공: 202 접수, 200 이미 저장
  saveError?: SaveErrorView // 저장 실패 안내(저장 창 안에 보인다)
}

/** 목록 loader: 주소 쿼리 조건으로 글 목록을 불러온다. 불러오지 못하면 화면 안에서 오류 안내를 보이도록 status로 알린다. */
export async function listLoader({ request }: LoaderFunctionArgs): Promise<ListLoaderData> {
  // 1. 주소 쿼리를 조건으로 바꾸고 목록을 조회한다(화면을 옮기면 request.signal로 요청이 취소된다)
  const query = parseListQuery(new URL(request.url).searchParams)
  let list: ArticleListData
  try {
    list = await fetchArticles({ q: query.q, readStatus: query.readStatus, tag: query.tag, page: query.page - 1 }, request.signal)
  } catch (error) {
    // 2. 예상 가능한 API 오류는 목록 영역의 오류 안내로 보인다. 로그인 이동(redirect)과 취소는 그대로 던진다
    if (error instanceof ApiError) return { status: 'error' }
    throw error
  }

  // 3. 글이 있는데 요청한 쪽이 범위 밖이면(삭제로 쪽 수가 줄었을 때 등) 첫 쪽으로 보낸다
  if (list.items.length === 0 && list.totalElements > 0 && query.page > 1) {
    throw redirect(listUrl({ ...query, page: 1 }))
  }
  return { status: 'ok', list }
}

/** 목록 action: 글 저장(intent=save) 또는 글 하나의 읽음 상태 바꾸기. 성공하면 React Router가 loader를 다시 불러 목록이 갱신된다. */
export async function listAction({ request }: ActionFunctionArgs): Promise<ListActionResult> {
  const form = await request.formData()
  if (form.get('intent') === 'save') {
    try {
      const { article, alreadySaved } = await saveArticle(String(form.get('url') ?? '').trim())
      return { saved: { kind: alreadySaved ? 'duplicate' : 'accepted', articleId: article.id } }
    } catch (error) {
      if (error instanceof ApiError) return { saveError: saveErrorView(error) }
      throw error
    }
  }
  const articleId = String(form.get('articleId') ?? '')
  try {
    await setArticleRead(articleId, form.get('isRead') === 'true')
    return { articleId }
  } catch (error) {
    if (error instanceof ApiError) return { articleId, message: errorMessage(error) }
    throw error
  }
}

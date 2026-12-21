import { apiRequest } from './client'
import type { ArticleDetail, ArticleListData, ArticleSummary, ManualContentRequest, ReadStatus } from './types'

export interface ArticleListParams {
  q?: string // 제목·출처 검색어(최대 100자)
  readStatus?: ReadStatus // 기본 ALL
  tag?: string // AI 태그 하나
  page?: number // 0부터 시작(API.md 1.4)
}

/** 글 목록 요청 주소를 만든다. 기본값인 값은 보내지 않아 주소를 짧게 둔다. */
export function articlesListPath(params: ArticleListParams): string {
  const search = new URLSearchParams()
  if (params.q) search.set('q', params.q)
  if (params.readStatus && params.readStatus !== 'ALL') search.set('readStatus', params.readStatus)
  if (params.tag) search.set('tag', params.tag)
  if (params.page) search.set('page', String(params.page))
  const query = search.toString()
  return query ? `/api/articles?${query}` : '/api/articles'
}

/** 검색·읽음·태그 조건으로 글 목록을 조회한다(API.md 8번). */
export async function fetchArticles(params: ArticleListParams, signal?: AbortSignal): Promise<ArticleListData> {
  const { data } = await apiRequest<ArticleListData>(articlesListPath(params), { signal })
  return data
}

/** 글의 읽음 상태를 바꾼다(API.md 10번). 데모는 서버가 403 DEMO_READ_ONLY로 막는다. */
export async function setArticleRead(articleId: string, isRead: boolean): Promise<void> {
  await apiRequest<{ id: number; isRead: boolean }>(`/api/articles/${encodeURIComponent(articleId)}/read`, {
    method: 'PATCH',
    body: { isRead },
  })
}

/** 본문을 직접 넣는다(API.md 22번). 응답은 글 상세(9번)와 같지만 화면은 loader 재조회로 갱신하므로 쓰지 않는다. */
export async function saveManualContent(articleId: string, request: ManualContentRequest): Promise<void> {
  await apiRequest<ArticleDetail>(`/api/articles/${encodeURIComponent(articleId)}/content`, {
    method: 'PUT',
    body: request,
  })
}

/** 글 한 건의 상세(요약·태그·정제 본문)를 조회한다(API.md 9번). 조회만으로는 읽음이 바뀌지 않는다. */
export async function fetchArticle(articleId: string, signal?: AbortSignal): Promise<ArticleDetail> {
  const { data } = await apiRequest<ArticleDetail>(`/api/articles/${encodeURIComponent(articleId)}`, { signal })
  return data
}

/** URL을 저장한다(API.md 7번). 202는 새 글 접수, 200은 이미 저장된 글(한도 미차감)이다. */
export async function saveArticle(url: string): Promise<{ article: ArticleSummary; alreadySaved: boolean }> {
  const { data, status } = await apiRequest<ArticleSummary>('/api/articles', { method: 'POST', body: { url } })
  return { article: data, alreadySaved: status === 200 }
}

/** 글을 삭제한다(API.md 11번). 데모는 서버가 403 DEMO_READ_ONLY로 막는다. */
export async function deleteArticle(articleId: string): Promise<void> {
  await apiRequest<null>(`/api/articles/${encodeURIComponent(articleId)}`, { method: 'DELETE' })
}

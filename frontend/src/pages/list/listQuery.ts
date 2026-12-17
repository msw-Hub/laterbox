import type { ReadStatus } from '../../api/types'

// 목록 화면의 검색어·읽음 필터·태그·쪽은 주소 쿼리에 둔다. 새로고침과 뒤로 가기에도 유지된다(frontend.md 4절).
export interface ListQuery {
  q: string
  readStatus: ReadStatus
  tag: string
  page: number // 주소와 화면에서는 1부터 센다(API는 0부터)
}

const READ_STATUSES: ReadStatus[] = ['ALL', 'UNREAD', 'READ']

/** 주소 쿼리를 읽어 목록 조건으로 바꾼다. 잘못된 값은 기본값으로 둔다. */
export function parseListQuery(params: URLSearchParams): ListQuery {
  const readStatus = params.get('readStatus') as ReadStatus
  const page = Number(params.get('page'))
  return {
    q: (params.get('q') ?? '').trim(),
    readStatus: READ_STATUSES.includes(readStatus) ? readStatus : 'ALL',
    tag: (params.get('tag') ?? '').trim(),
    page: Number.isInteger(page) && page >= 1 ? page : 1,
  }
}

/** 목록 조건을 주소 쿼리 문자열(? 없이)로 만든다. 기본값은 넣지 않는다. */
export function buildListSearch(query: ListQuery): string {
  const params = new URLSearchParams()
  if (query.q) params.set('q', query.q)
  if (query.readStatus !== 'ALL') params.set('readStatus', query.readStatus)
  if (query.tag) params.set('tag', query.tag)
  if (query.page > 1) params.set('page', String(query.page))
  return params.toString()
}

/** 검색어·읽음·태그 중 하나라도 걸려 있는지. */
export function hasListCondition(query: ListQuery): boolean {
  return Boolean(query.q || query.tag || query.readStatus !== 'ALL')
}

/** 결과가 없을 때 보여 줄 "어떤 조건인지" 문구. */
export function describeCondition(query: ListQuery): string {
  const parts: string[] = []
  if (query.q) parts.push(`검색어 "${query.q}"`)
  if (query.readStatus === 'UNREAD') parts.push('안 읽음')
  if (query.readStatus === 'READ') parts.push('읽음')
  if (query.tag) parts.push(`태그 #${query.tag}`)
  return `${parts.join(', ')} 조건에 맞는 글을 찾지 못했습니다.`
}

/** 목록 조건에 해당하는 화면 주소. 조건이 없으면 "/"다. */
export function listUrl(query: ListQuery): string {
  const search = buildListSearch(query)
  return search ? `/?${search}` : '/'
}

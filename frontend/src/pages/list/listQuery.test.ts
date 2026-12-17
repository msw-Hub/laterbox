import { describe, expect, it } from 'vitest'
import { articlesListPath } from '../../api/articles'
import { buildListSearch, describeCondition, listUrl, parseListQuery } from './listQuery'

describe('parseListQuery', () => {
  // 막는 사고: 주소에 이상한 값이 들어와도 화면이 깨지거나 API에 잘못된 값이 나감
  it('잘못된 값은 기본값으로 읽는다', () => {
    const query = parseListQuery(new URLSearchParams('readStatus=BOGUS&page=-3&q=%20abc%20'))
    expect(query).toEqual({ q: 'abc', readStatus: 'ALL', tag: '', page: 1 })
    expect(parseListQuery(new URLSearchParams('page=2.5')).page).toBe(1)
  })

  it('주소의 조건을 그대로 읽는다', () => {
    expect(parseListQuery(new URLSearchParams('q=k8s&readStatus=UNREAD&tag=SSRF&page=3'))).toEqual({
      q: 'k8s',
      readStatus: 'UNREAD',
      tag: 'SSRF',
      page: 3,
    })
  })
})

describe('buildListSearch / listUrl', () => {
  // 막는 사고: 조건을 바꿀 때 다른 조건이 사라져 "검색과 함께 거는" 동작이 깨짐
  it('기본값은 넣지 않고 조건은 모두 담는다', () => {
    expect(listUrl({ q: '', readStatus: 'ALL', tag: '', page: 1 })).toBe('/')
    expect(buildListSearch({ q: '한글', readStatus: 'READ', tag: 'SSRF', page: 2 })).toBe(
      'q=%ED%95%9C%EA%B8%80&readStatus=READ&tag=SSRF&page=2',
    )
  })
})

describe('describeCondition', () => {
  it('걸린 조건을 모두 문구에 담는다', () => {
    expect(describeCondition({ q: 'x', readStatus: 'UNREAD', tag: 'SSRF', page: 1 })).toBe(
      '검색어 "x", 안 읽음, 태그 #SSRF 조건에 맞는 글을 찾지 못했습니다.',
    )
  })
})

describe('articlesListPath', () => {
  // 막는 사고: 화면의 1부터 세는 쪽을 API의 0부터 세는 쪽으로 바꾸지 않아 한 쪽씩 어긋남은 loader에서 처리하므로 여기서는 값을 그대로 보낸다
  it('기본값은 보내지 않고 조건은 쿼리로 보낸다', () => {
    expect(articlesListPath({})).toBe('/api/articles')
    expect(articlesListPath({ q: 'a b', readStatus: 'ALL', page: 0 })).toBe('/api/articles?q=a+b')
    expect(articlesListPath({ readStatus: 'UNREAD', tag: 'SSRF', page: 2 })).toBe('/api/articles?readStatus=UNREAD&tag=SSRF&page=2')
  })
})

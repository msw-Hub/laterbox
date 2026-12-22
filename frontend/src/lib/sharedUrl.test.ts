import { describe, expect, it } from 'vitest'
import { loginPath } from './safeNextPath'
import { pickSharedUrl, savePath } from './sharedUrl'

const ORIGIN = 'https://laterbox.example'

describe('pickSharedUrl', () => {
  // 막는 사고: 휴대폰에서 공유했는데 저장 창이 비어 있거나, 제목·문장 부호까지 주소로 들어감
  it.each([
    [{ url: 'https://a.example/1' }, 'https://a.example/1'], // 북마클릿·크롬 확장
    [{ url: 'https://a.example/1', text: 'https://b.example' }, 'https://a.example/1'], // url이 먼저
    [{ url: '', title: '글 제목', text: 'https://a.example/1' }, 'https://a.example/1'], // 안드로이드 크롬
    [{ text: '글 제목\nhttps://a.example/1?id=2&x=3 에서 읽기' }, 'https://a.example/1?id=2&x=3'], // 제목과 섞여 옴
    [{ title: 'https://a.example/1' }, 'https://a.example/1'], // 제목 칸에 주소
    [{ text: '(참고: https://a.example/1).' }, 'https://a.example/1'], // 뒤에 붙은 문장 부호
    [{ text: 'https://ko.wikipedia.org/wiki/자바_(언어)' }, 'https://ko.wikipedia.org/wiki/자바_(언어)'], // 괄호로 끝나는 주소
    [{ text: '주소 없는 글' }, null],
    [{ text: 'javascript:alert(1)' }, null], // 글 속에서는 http·https만 고른다
    [{}, null],
  ])('%o → %s', (values, expected) => {
    expect(pickSharedUrl(new URLSearchParams(values as Record<string, string>))).toBe(expected)
  })
})

describe('savePath', () => {
  // 막는 사고: 긴 글을 공유한 뒤 로그인하면 돌아갈 경로가 길이 상한(2,048자)에 걸려 저장할 주소를 잃음
  it('긴 공유 글도 주소만 남겨 로그인 뒤 저장 창으로 돌아온다', () => {
    const shared = new URLSearchParams({ title: '가'.repeat(500), text: `${'나'.repeat(500)} https://a.example/1` })
    const path = savePath(shared)
    expect(path).toBe('/save?url=https%3A%2F%2Fa.example%2F1')
    expect(new URLSearchParams(loginPath(path, ORIGIN, false).split('?')[1]).get('next')).toBe(path)
  })

  it('주소가 없으면 빈 저장 창을 연다', () => {
    expect(savePath(new URLSearchParams({ text: '메모' }))).toBe('/save')
  })
})

import { describe, expect, it } from 'vitest'
import { findTourScene, neighborScene } from './demoTour'

// 막는 사고: 주소의 tour 값이 이상하면 투어가 엉뚱한 장면으로 뜨거나 화면이 깨지고,
// 장면 순서가 어긋나면 목록 → 읽기 화면으로 넘어가는 곳에서 투어가 끊긴다.
describe('demoTour', () => {
  it.each([null, '', '9', '7', 'tour', '<script>'])('모르는 tour 값 %s 는 투어를 띄우지 않는다', (raw) => {
    expect(findTourScene(raw)).toBeNull()
  })

  it('장면은 처음부터 끝까지 정해진 순서로 이어지고 화면은 목록에서 읽기로 한 번만 넘어간다', () => {
    // given
    const visited: string[] = []
    let scene = findTourScene('1')

    // when
    while (scene) {
      visited.push(`${scene.id}:${scene.page}`)
      scene = neighborScene(scene.id, 1)
    }

    // then
    expect(visited).toEqual([
      '1:list', '2-btn:list', '2-modal:list', '3:list', '4:list', '5:list', '6:list', '7-click:list',
      '7-summary:read', '8:read',
    ])
    expect(neighborScene('1', -1)).toBeNull()
  })
})

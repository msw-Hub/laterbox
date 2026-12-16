import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      // 개발 중에는 /api 요청을 개발 PC Docker의 api 컨테이너(8080)로 넘긴다.
      // 브라우저가 붙인 Origin(http://localhost:5173)은 프록시가 바꾸지 않고 그대로 전달하므로,
      // 서버의 Origin 검사(SEC-04)는 허용 출처에 5173이 든 개발 설정(ALLOWED_ORIGINS)으로 통과한다.
      // changeOrigin은 Host 헤더만 대상 주소로 바꾸며 Origin과 무관하다. 쓰지 않는다.
      '/api': {
        target: 'http://localhost:8080',
      },
    },
  },
  test: {
    // API 공통부와 순수 함수만 시험하므로 브라우저 환경(jsdom)은 쓰지 않는다
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
})

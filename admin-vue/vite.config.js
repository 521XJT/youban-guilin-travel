import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 构建产物直接输出到 admin，由后端静态托管：
//   访问地址 http://127.0.0.1:18080/admin/
export default defineConfig({
  plugins: [vue()],
  base: '/admin/',
  build: {
    outDir: '../admin',
    emptyOutDir: true
  },
  server: {
    port: 5173,
    // 开发模式下把 /api 代理到后端，避免跨域
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:18080',
        changeOrigin: true
      }
    }
  }
})
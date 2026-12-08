import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      },
      '/uploads': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      }
    }
  },
  test: {
    environment: 'jsdom',
    globals: true,
    // 每个测试文件都要新建一次 jsdom，环境开销占总时长七成以上，
    // 机器有负载时挂载能超过默认的 5 秒。放宽到 15 秒，避免随机红灯。
    testTimeout: 15000,
    hookTimeout: 15000,
  },
})

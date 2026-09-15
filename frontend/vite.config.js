import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'path'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src')
    }
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/uploads': {
        target: 'http://localhost:8080',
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
    pool: 'threads',
    isolate: false,
    maxWorkers: 1,
    minWorkers: 1,
  },
})

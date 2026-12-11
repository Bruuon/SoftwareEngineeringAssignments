import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'

const projectRoot = fileURLToPath(new URL('../', import.meta.url))
const amapService = '/_AMapService'

export default defineConfig(({ mode }) => {
  const { AMAP_KEY, AMAP_SECURITY_JS_CODE } = loadEnv(mode, projectRoot, 'AMAP_')
  const apiTarget = process.env.VITE_API_TARGET || 'http://127.0.0.1:8080'
  const serveMapConfig = (server) => {
    server.middlewares.use('/amap-config.json', (_request, response) => {
      response.setHeader('Content-Type', 'application/json')
      response.setHeader('Cache-Control', 'no-store')
      response.end(JSON.stringify({ key: AMAP_SECURITY_JS_CODE ? AMAP_KEY || '' : '' }))
    })
  }

  return {
    plugins: [
      vue(),
      {
        name: 'dev-amap-config',
        configureServer: serveMapConfig,
        configurePreviewServer: serveMapConfig,
      },
    ],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      proxy: {
        '/api': {
          target: apiTarget,
          changeOrigin: true,
        },
        '/uploads': {
          target: apiTarget,
          changeOrigin: true,
        },
        ...(AMAP_KEY && AMAP_SECURITY_JS_CODE && {
          '^/_AMapService/v[0-9]+/': {
            target: 'https://restapi.amap.com',
            changeOrigin: true,
            rewrite(path) {
              const url = new URL(path, 'http://localhost')
              url.searchParams.set('jscode', AMAP_SECURITY_JS_CODE)
              return url.pathname.slice(amapService.length) + url.search
            },
            configure(proxy) {
              proxy.on('proxyReq', (request) => {
                request.removeHeader('cookie')
                request.removeHeader('authorization')
              })
            },
          },
        }),
      },
    },
    test: {
      environment: 'jsdom',
      globals: true,
      // 每个测试文件都要新建一次 jsdom，环境开销占总时长七成以上，
      // 机器有负载时挂载能超过默认的 5 秒。放宽到 15 秒，避免随机红灯。
      testTimeout: 15000,
      hookTimeout: 15000,
    },
  }
})

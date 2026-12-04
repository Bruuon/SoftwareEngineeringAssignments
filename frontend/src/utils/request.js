import axios from 'axios'

const request = axios.create({
  baseURL: '/api/v1',
  timeout: 10000,
  withCredentials: true,
})

// 导购对话最多包含六次模型往返，普通交易接口继续使用较短的超时。
request.interceptors.request.use(config => {
  if (config.method === 'post' && config.url?.startsWith('/agent/sessions/')) {
    config.timeout = 240000
  }
  return config
})

// 响应拦截器：统一处理 Result 结构
request.interceptors.response.use(
  (response) => {
    // 204 无内容，直接返回 null
    if (response.status === 204) {
      return null
    }

    const result = response.data

    // code=1 表示成功，返回 data
    if (result.code === 1) {
      return result.data
    }

    // code=0 表示业务失败，抛出 msg
    return Promise.reject(new Error(result.msg || '操作失败'))
  },
  (error) => {
    // HTTP 异常，抛出后端 msg 或默认提示
    const msg = error.response?.data?.msg || '请求失败'
    return Promise.reject(new Error(msg))
  }
)

export default request
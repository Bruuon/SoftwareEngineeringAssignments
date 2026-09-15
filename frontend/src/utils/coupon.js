// 幂等键：同一次点击重试复用同一个 requestId，后端据此去重
export const newRequestId = () =>
  (globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(16).slice(2)}`)

// 模板接口返回的金额是分
export const fenToYuan = (fen) => (Number(fen || 0) / 100).toFixed(2)

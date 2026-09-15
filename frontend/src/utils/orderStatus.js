const ORDER_STATUS_TEXT = {
  1: '待付款',
  2: '待派送',
  3: '已派送',
  4: '已完成',
  5: '已取消',
}

const ORDER_STATUS_TAG_TYPE = {
  1: 'warning',
  2: 'primary',
  3: 'primary',
  4: 'success',
  5: 'info',
}

export const getOrderStatusText = (status) => {
  if (status === null || status === undefined) return '状态未知'
  return ORDER_STATUS_TEXT[status] || `未知状态（${status}）`
}

export const getOrderStatusTagType = (status) => ORDER_STATUS_TAG_TYPE[status] || 'info'

export const REFUND_STATUS = {
  MERCHANT_PENDING: '待售后',
  MERCHANT_REJECTED: '拒绝退款',
  PLATFORM_PENDING: '平台处理中',
  PLATFORM_REJECTED: '平台驳回退款申请',
  REFUNDED: '已退款',
  WITHDRAWN: '已撤回',
}

export const REFUND_REASONS = {
  NOT_RECEIVED: '未收到餐',
  WRONG_OR_MISSING_ITEMS: '错送或漏送',
  FOOD_QUALITY: '餐品质量问题',
  OTHER: '其他',
}

export function refundDestination(paymentMethod, amount) {
  if (Number(amount) === 0) return '实付 ¥0.00，无需退回款项'
  return paymentMethod === 2 ? '原付款钱包' : '原模拟支付渠道'
}

export const refundTime = (value) => value?.replace('T', ' ').slice(0, 16)
export const refundMoney = (value) => `¥${Number(value ?? 0).toFixed(2)}`

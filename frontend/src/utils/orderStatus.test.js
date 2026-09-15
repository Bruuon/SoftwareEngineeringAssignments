import { describe, expect, it } from 'vitest'

import { getOrderStatusTagType, getOrderStatusText } from './orderStatus'

describe('order status display', () => {
  it('maps backend order status numbers to Chinese text', () => {
    expect(getOrderStatusText(1)).toBe('待付款')
    expect(getOrderStatusText(2)).toBe('待派送')
    expect(getOrderStatusText(3)).toBe('已派送')
    expect(getOrderStatusText(4)).toBe('已完成')
    expect(getOrderStatusText(5)).toBe('已取消')
  })

  it('safely displays missing and unknown statuses', () => {
    expect(getOrderStatusText(null)).toBe('状态未知')
    expect(getOrderStatusText(undefined)).toBe('状态未知')
    expect(getOrderStatusText(6)).toBe('未知状态（6）')
  })

  it('returns tag types for known and unknown statuses', () => {
    expect(getOrderStatusTagType(1)).toBe('warning')
    expect(getOrderStatusTagType(2)).toBe('primary')
    expect(getOrderStatusTagType(3)).toBe('primary')
    expect(getOrderStatusTagType(4)).toBe('success')
    expect(getOrderStatusTagType(5)).toBe('info')
    expect(getOrderStatusTagType(6)).toBe('info')
  })
})

import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CouponView from './CouponView.vue'

import {
  claimCoupon,
  getClaimableTemplates,
  getMyCoupons,
  inflateCoupon,
} from '../../api/coupon'

vi.mock('../../api/coupon', () => ({
  claimCoupon: vi.fn(),
  getClaimableTemplates: vi.fn(),
  getMyCoupons: vi.fn(),
  inflateCoupon: vi.fn(),
}))

const coupons = [
  {
    code: 'CPN1',
    templateName: '满30减12',
    type: 2,
    faceValue: 12,
    threshold: 30,
    validTo: '2026-09-30T23:59:59',
    status: 1,
    inflatable: false,
  },
]

const inflatableCoupon = {
  code: 'CPN2',
  templateName: '膨胀红包',
  type: 1,
  faceValue: 5,
  threshold: 0,
  validTo: '2026-09-30T23:59:59',
  status: 1,
  inflatable: true,
  inflateMode: 1,
  inflateCount: 0,
  inflateTimes: 3,
  inflateMax: 20,
}

// 模板实体金额是分
const templates = [
  { id: 5, name: '新人无门槛 5 元', type: 1, faceValue: 500, threshold: 0, remainingStock: 10 },
]

async function mountView() {
  return mount(CouponView, {
    global: {
      stubs: {
        ElButton: {
          props: ['disabled'],
          emits: ['click'],
          template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
        ElEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
        ElTag: { template: '<span><slot /></span>' },
        ElRadioButton: {
          props: ['label', 'modelValue'],
          emits: ['update:modelValue'],
          template: '<label><input type="radio" :value="label" :checked="modelValue === label" @change="$emit(\'update:modelValue\', label)" /><slot /></label>',
        },
        ElRadioGroup: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<div><slot /></div>',
        },
      },
    },
  })
}

function button(wrapper, text) {
  return wrapper.findAll('button').find((item) => item.text().includes(text))
}

describe('CouponView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMyCoupons.mockResolvedValue(coupons)
    getClaimableTemplates.mockResolvedValue(templates)
  })

  it('loads unused coupons and claimable templates on mount', async () => {
    await mountView()
    await flushPromises()

    expect(getMyCoupons).toHaveBeenCalledWith('unused')
    expect(getClaimableTemplates).toHaveBeenCalled()
  })

  it('shows coupon name, face value, threshold and expiry', async () => {
    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('满30减12')
    expect(wrapper.text()).toContain('12.00')
    expect(wrapper.text()).toContain('30.00')
    expect(wrapper.text()).toContain('2026-09-30')
  })

  it('switches tab and reloads coupons', async () => {
    const wrapper = await mountView()
    await flushPromises()
    const usedRadio = wrapper.find('input[type="radio"][value="used"]')
    expect(usedRadio.exists()).toBe(true)
    if (!usedRadio.exists()) return
    await usedRadio.trigger('change')
    await flushPromises()

    expect(getMyCoupons).toHaveBeenLastCalledWith('used')
  })

  it('shows claimable templates with face value in yuan', async () => {
    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('新人无门槛 5 元')
    expect(wrapper.text()).toContain('5.00')
    expect(wrapper.text()).not.toContain('500.00')
  })

  it('claims a template and reloads coupons', async () => {
    claimCoupon.mockResolvedValue({ code: 'CPN9' })

    const wrapper = await mountView()
    await flushPromises()
    getMyCoupons.mockClear()
    const claimButton = button(wrapper, '领取')
    expect(claimButton).toBeTruthy()
    if (!claimButton) return
    await claimButton.trigger('click')
    await flushPromises()

    expect(claimCoupon).toHaveBeenCalledWith(5, expect.any(String))
    expect(getMyCoupons).toHaveBeenCalled()
  })

  it('shows error message when claim fails', async () => {
    claimCoupon.mockRejectedValue(new Error('红包已抢完'))

    const wrapper = await mountView()
    await flushPromises()
    const claimButton = button(wrapper, '领取')
    expect(claimButton).toBeTruthy()
    if (!claimButton) return
    await claimButton.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('红包已抢完')
  })

  it('inflates an inflatable coupon and shows the new value', async () => {
    getMyCoupons.mockResolvedValue([inflatableCoupon])
    inflateCoupon.mockResolvedValue({ code: 'CPN2', before: 5, after: 8, delta: 3, remainingTimes: 2, reachedMax: false })

    const wrapper = await mountView()
    await flushPromises()
    const inflateButton = button(wrapper, '膨胀')
    expect(inflateButton).toBeTruthy()
    if (!inflateButton) return
    await inflateButton.trigger('click')
    await flushPromises()

    expect(inflateCoupon).toHaveBeenCalledWith('CPN2', expect.any(String))
    expect(wrapper.text()).toContain('8.00')
  })

  it('shows one inflate button per task for a task-mode coupon', async () => {
    getMyCoupons.mockResolvedValue([
      { ...inflatableCoupon, inflateMode: 2, inflateTaskRules: { BROWSE_SHOPS: 2, SHARE: 3 } },
    ])
    inflateCoupon.mockResolvedValue({ code: 'CPN2', before: 5, after: 7, delta: 2, remainingTimes: 2, reachedMax: false })

    const wrapper = await mountView()
    await flushPromises()
    const taskButtons = wrapper.findAll('button').filter((b) => b.text().endsWith('膨胀'))
    expect(taskButtons).toHaveLength(2)
    await taskButtons[0].trigger('click')
    await flushPromises()

    expect(inflateCoupon).toHaveBeenCalledWith('CPN2', expect.any(String), 'BROWSE_SHOPS')
  })

  it('hides inflate action for a used coupon', async () => {
    getMyCoupons.mockResolvedValue([{ ...inflatableCoupon, status: 3 }])

    const wrapper = await mountView()
    await flushPromises()

    expect(button(wrapper, '膨胀')).toBeUndefined()
    expect(wrapper.text()).toContain('已使用')
  })

  it('does not show inflate action for a non-inflatable coupon', async () => {
    const wrapper = await mountView()
    await flushPromises()

    expect(button(wrapper, '膨胀')).toBeUndefined()
  })

  it('shows empty message when no coupons', async () => {
    getMyCoupons.mockResolvedValue([])

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('暂无红包')
  })
})

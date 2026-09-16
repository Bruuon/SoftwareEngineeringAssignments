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
  { id: 5, name: '新人无门槛 5 元', type: 1, faceValue: 500, threshold: 0, remainingStock: 10, claimedCount: 0, claimLimit: 1, claimable: true },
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
    getClaimableTemplates.mockResolvedValue(templates.map((template) => ({ ...template })))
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

  it('claims a template and updates local coupon state without reloading the page', async () => {
    claimCoupon.mockResolvedValue({
      code: 'CPN9',
      templateId: 5,
      templateName: '新人无门槛 5 元',
      type: 1,
      faceValue: 5,
      threshold: 0,
      status: 1,
      validTo: '2026-09-30T23:59:59',
    })

    const wrapper = await mountView()
    await flushPromises()
    getMyCoupons.mockClear()
    const claimButton = button(wrapper, '领取')
    expect(claimButton).toBeTruthy()
    if (!claimButton) return
    await claimButton.trigger('click')
    await flushPromises()

    expect(claimCoupon).toHaveBeenCalledWith(5, expect.any(String))
    expect(getMyCoupons).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('已领取')
  })

  it('shows claim action when claimed count is below the limit', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 1, claimLimit: 2, perUserLimit: 2, claimable: true },
    ])

    const wrapper = await mountView()
    await flushPromises()

    expect(button(wrapper, '领取')).toBeTruthy()
    expect(button(wrapper, '已领取')).toBeUndefined()
  })

  it('shows claimed state when claimed count equals the limit', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 1, claimLimit: 1, claimable: false, unavailableReason: '已达领取上限' },
    ])

    const wrapper = await mountView()
    await flushPromises()
    const claimedButton = button(wrapper, '已领取')

    expect(claimedButton).toBeTruthy()
    expect(claimedButton.attributes('disabled')).toBeDefined()
  })

  it('shows claimed state when claimed count exceeds the limit', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 2, claimLimit: 1, claimable: false, unavailableReason: '已达领取上限' },
    ])

    const wrapper = await mountView()
    await flushPromises()

    expect(button(wrapper, '已领取')).toBeTruthy()
  })

  it('restores claimed state after remounting the page', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 1, claimLimit: 1, claimable: false, unavailableReason: '已达领取上限' },
    ])

    const wrapper = await mountView()
    await flushPromises()
    wrapper.unmount()
    const remounted = await mountView()
    await flushPromises()

    expect(button(remounted, '已领取')).toBeTruthy()
  })

  it('does not call claim api when template is already claimed', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 1, claimLimit: 1, claimable: false, unavailableReason: '已达领取上限' },
    ])

    const wrapper = await mountView()
    await flushPromises()
    const claimedButton = button(wrapper, '已领取')
    expect(claimedButton).toBeTruthy()
    if (!claimedButton) return
    await claimedButton.trigger('click')
    await flushPromises()

    expect(claimCoupon).not.toHaveBeenCalled()
  })

  it('keeps claimable when a successful claim remains below multi-claim limit', async () => {
    getClaimableTemplates.mockResolvedValue([
      { ...templates[0], claimedCount: 0, claimLimit: 2, perUserLimit: 2, claimable: true },
    ])
    claimCoupon.mockResolvedValue({ code: 'CPN9', templateId: 5, status: 1, templateName: '新人无门槛 5 元', type: 1, faceValue: 5, threshold: 0 })

    const wrapper = await mountView()
    await flushPromises()
    const claimButton = button(wrapper, '领取')
    expect(claimButton).toBeTruthy()
    if (!claimButton) return
    await claimButton.trigger('click')
    await flushPromises()

    expect(button(wrapper, '领取')).toBeTruthy()
    expect(button(wrapper, '已领取')).toBeUndefined()
  })

  it('does not reuse claimed state across users because templates are reloaded', async () => {
    getClaimableTemplates
      .mockResolvedValueOnce([
        { ...templates[0], claimedCount: 1, claimLimit: 1, claimable: false, unavailableReason: '已达领取上限' },
      ])
      .mockResolvedValueOnce([
        { ...templates[0], claimedCount: 0, claimLimit: 1, claimable: true },
      ])

    const first = await mountView()
    await flushPromises()
    expect(button(first, '已领取')).toBeTruthy()
    first.unmount()

    const second = await mountView()
    await flushPromises()
    expect(button(second, '领取')).toBeTruthy()
    expect(button(second, '已领取')).toBeUndefined()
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

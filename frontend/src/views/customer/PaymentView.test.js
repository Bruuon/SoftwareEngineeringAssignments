import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { getAddresses } from '../../api/address'
import { getCartItems } from '../../api/cart'
import { createOrder } from '../../api/order'
import { getCouponOptions } from '../../api/coupon'

const routerMocks = vi.hoisted(() => ({
  push: vi.fn(),
  route: {
    params: {
      shopId: '900001',
    },
  },
}))

vi.mock('vue-router', () => ({
  useRoute: () => routerMocks.route,
  useRouter: () => ({
    push: routerMocks.push,
  }),
}))

vi.mock('../../api/address', () => ({
  getAddresses: vi.fn(),
}))

vi.mock('../../api/cart', () => ({
  getCartItems: vi.fn(),
}))

vi.mock('../../api/order', () => ({
  createOrder: vi.fn(),
}))

vi.mock('../../api/coupon', () => ({
  getCouponOptions: vi.fn(),
}))

const couponOptions = [
  { code: 'CPN1', templateName: '满30减12', type: 2, faceValue: 12, usable: true, discount: 12, reason: null, target: 'ITEMS' },
  { code: 'CPN2', templateName: '满50减20', type: 2, faceValue: 20, usable: false, discount: 0, reason: '还差 14 元', target: 'ITEMS' },
]

const addresses = [
  {
    id: 900101,
    consignee: '张三',
    phone: '13900000001',
    region: '上海市浦东新区',
    addressDetail: '世纪大道100号',
    isDefault: 1,
  },
  {
    id: 900102,
    consignee: '李四',
    phone: '13900000002',
    region: '杭州市西湖区',
    addressDetail: '文三路200号',
    isDefault: 0,
  },
]

const cartGroups = [
  {
    shopId: 900001,
    shopName: '演示轻食店',
    orderable: true,
    unorderableReason: null,
    totalAmount: 36,
    items: [
      {
        id: 910001,
        itemName: '招牌牛肉饭',
        unitPrice: 18,
        quantity: 2,
        amount: 36,
        available: true,
      },
    ],
  },
  {
    shopId: 900002,
    shopName: '另一家店',
    orderable: true,
    totalAmount: 12,
    items: [{ id: 910002, itemName: '不应显示的商品', quantity: 1, amount: 12 }],
  },
]

let paymentView
let paymentViewLoadFailed = false

async function resolvePaymentView() {
  if (!paymentView && !paymentViewLoadFailed) {
    try {
      paymentView = (await import('./PaymentView.vue')).default
    } catch {
      paymentViewLoadFailed = true
    }
  }

  return paymentView || { template: '<div></div>' }
}

async function mountView() {
  return mount(await resolvePaymentView(), {
    global: {
      stubs: {
        ElButton: {
          props: ['disabled'],
          template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
        ElEmpty: { template: '<div><slot />暂无可提交订单</div>' },
        ElForm: { template: '<form @submit.prevent><slot /></form>' },
        ElFormItem: { template: '<label><slot /></label>' },
        ElInput: {
          props: ['modelValue', 'placeholder'],
          emits: ['update:modelValue'],
          template: '<input :placeholder="placeholder" :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
        },
        ElRadio: {
          props: ['label', 'modelValue', 'disabled'],
          emits: ['update:modelValue'],
          template: '<label><input type="radio" :value="label" :disabled="disabled" :checked="modelValue === label" @change="$emit(\'update:modelValue\', label)" /><slot /></label>',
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

function submitButton(wrapper) {
  const button = wrapper.findAll('button').find((item) => item.text().includes('提交订单'))
  expect(button).toBeTruthy()
  return button
}

async function setInput(wrapper, placeholder, value) {
  const input = wrapper.find(`input[placeholder="${placeholder}"]`)
  expect(input.exists()).toBe(true)
  await input.setValue(value)
}

vi.mock('../../api/wallet', () => ({ getWallet: vi.fn() }))
import { getWallet } from '../../api/wallet'

describe('PaymentView', () => {
  it.each([[100, true], [1, false]])('钱包可用支付能力为 %s 时校验并提交', async (available, enough) => {
    getWallet.mockResolvedValue({ balance: { availableBalance: available, availableCredit: 0 } })
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockResolvedValue({ id: 99 })
    const view = await mountView()
    await flushPromises()
    await view.get('input[name="paymentMethod"][value="2"]').setValue()
    await submitButton(view).trigger('click')
    await flushPromises()
    if (enough) {
      expect(createOrder).toHaveBeenCalledWith(expect.objectContaining({ paymentMethod: 2 }))
    } else {
      expect(createOrder).not.toHaveBeenCalled()
      expect(view.text()).toContain('余额不足')
    }
  })

  beforeEach(() => {
    vi.clearAllMocks()
    routerMocks.route.params.shopId = '900001'
    getCouponOptions.mockResolvedValue([])
  })

  it('submits the maximum usable points when the customer opts in', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockResolvedValue({ id: 99 })
    const view = await mountView()
    await flushPromises()

    await view.get('input[name="usePoints"]').setValue(true)
    await submitButton(view).trigger('click')

    expect(createOrder).toHaveBeenCalledWith(
      expect.objectContaining({ requestedPoints: 2147483647 }),
    )
  })

  it('loads addresses and cart items on mount', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)

    await mountView()
    await flushPromises()

    expect(getAddresses).toHaveBeenCalled()
    expect(getCartItems).toHaveBeenCalled()
  })

  it('selects the default address when submitting', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockResolvedValue({ id: 990001 })

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder).toHaveBeenCalledWith(expect.objectContaining({
      addressId: 900101,
    }))
  })

  it('shows current shop cart items and amount only', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('演示轻食店')
    expect(wrapper.text()).toContain('招牌牛肉饭')
    expect(wrapper.text()).toContain('36')
    expect(wrapper.text()).not.toContain('不应显示的商品')
  })

  it('does not submit without an address', async () => {
    getAddresses.mockResolvedValue([])
    getCartItems.mockResolvedValue(cartGroups)

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请选择收货地址')
  })

  it('does not submit without a matching cart group', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([{ ...cartGroups[0], shopId: 900099 }])

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('购物车不可提交')
  })

  it('does not submit an unorderable cart group', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([
      {
        ...cartGroups[0],
        orderable: false,
        unorderableReason: '店铺休息中',
      },
    ])

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('店铺休息中')
  })

  it('creates an order with shopId, addressId, remark and couponCode, then navigates to detail', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockResolvedValue({ id: 990001 })

    getCouponOptions.mockResolvedValue(couponOptions)

    const wrapper = await mountView()
    await flushPromises()
    await setInput(wrapper, '订单备注', '少放辣')
    const couponRadio = wrapper.find('input[type="radio"][value="CPN1"]')
    expect(couponRadio.exists()).toBe(true)
    if (couponRadio.exists()) await couponRadio.trigger('change')
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    const payload = createOrder.mock.calls[0][0]
    expect(payload).toMatchObject({
      shopId: 900001,
      addressId: 900101,
      remark: '少放辣',
      couponCode: 'CPN1',
    })
    expect(payload).not.toHaveProperty('addressBookId')
    expect(routerMocks.push).toHaveBeenCalledWith('/customer/orders/990001')
  })

  it('prevents duplicate submit while order creation is pending', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockReturnValue(new Promise(() => {}))

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await submitButton(wrapper).trigger('click')

    expect(createOrder).toHaveBeenCalledTimes(1)
  })

  it('shows an error message when order creation fails', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    createOrder.mockRejectedValue(new Error('下单失败'))

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('下单失败')
  })

  it('shows delivery fee row', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 20, deliveryFee: 3 }])

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('配送费')
    expect(wrapper.text()).toContain('3.00')
  })

  it('adds delivery fee into payable amount', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 20, deliveryFee: 3 }])

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('39.00')
  })

  it('does not submit below min order amount', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 50, deliveryFee: 3 }])

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('未达起送价')
    expect(wrapper.text()).toContain('14.00')
  })

  it('loads coupon options for the shop on mount', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)

    await mountView()
    await flushPromises()

    expect(getCouponOptions).toHaveBeenCalledWith(900001)
  })

  it('applies selected coupon discount to payable amount', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 20, deliveryFee: 3 }])
    getCouponOptions.mockResolvedValue(couponOptions)

    const wrapper = await mountView()
    await flushPromises()
    const couponRadio = wrapper.find('input[type="radio"][value="CPN1"]')
    expect(couponRadio.exists()).toBe(true)
    if (!couponRadio.exists()) return
    await couponRadio.trigger('change')

    expect(wrapper.text()).toContain('满30减12')
    expect(wrapper.text()).toContain('-￥12.00')
    expect(wrapper.text()).toContain('27.00')
  })

  it('disables unusable coupon and shows the reason', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    getCouponOptions.mockResolvedValue(couponOptions)

    const wrapper = await mountView()
    await flushPromises()
    const couponRadio = wrapper.find('input[type="radio"][value="CPN2"]')
    expect(couponRadio.exists()).toBe(true)
    expect(couponRadio.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('还差 14 元')
  })

  it('submits without couponCode when no coupon selected', async () => {
    getAddresses.mockResolvedValue(addresses)
    getCartItems.mockResolvedValue(cartGroups)
    getCouponOptions.mockResolvedValue(couponOptions)
    createOrder.mockResolvedValue({ id: 990001 })

    const wrapper = await mountView()
    await flushPromises()
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(createOrder.mock.calls[0][0].couponCode).toBeNull()
  })
})

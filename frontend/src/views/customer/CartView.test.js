import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CartView from './CartView.vue'
import {
  clearCart,
  deleteCartItem,
  getCartItems,
  updateCartItem,
} from '../../api/cart'

vi.mock('../../api/cart', () => ({
  clearCart: vi.fn(),
  deleteCartItem: vi.fn(),
  getCartItems: vi.fn(),
  updateCartItem: vi.fn(),
}))

const cartGroups = [
  {
    shopId: 900001,
    shopName: '演示轻食店',
    orderable: true,
    unorderableReason: null,
    totalAmount: 36.0,
    items: [
      {
        id: 910001,
        itemType: 1,
        productId: 900001,
        setmealId: null,
        itemName: '招牌牛肉饭',
        itemImage: null,
        dishFlavor: null,
        unitPrice: 18.0,
        quantity: 2,
        amount: 36.0,
        available: true,
        unavailableReason: null,
      },
    ],
  },
]

const routerPush = vi.fn()

function mountView() {
  return mount(CartView, {
    global: {
      stubs: {
        ElButton: { template: '<button @click="$emit(\'click\')"><slot /></button>' },
        ElCard: { template: '<section><slot /></section>' },
        ElInputNumber: {
          props: ['modelValue'],
          emits: ['update:modelValue', 'change'],
          template: '<input type="number" :value="modelValue" @change="$emit(\'change\', Number($event.target.value))" />',
        },
        ElEmpty: { template: '<div>购物车为空</div>' },
      },
      mocks: {
        $router: {
          back: vi.fn(),
          push: routerPush,
        },
      },
    },
  })
}

describe('CartView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loads cart items on mount', async () => {
    getCartItems.mockResolvedValue(cartGroups)

    mountView()
    await flushPromises()

    expect(getCartItems).toHaveBeenCalled()
  })

  it('shows cart shop, product, quantity and total amount', async () => {
    getCartItems.mockResolvedValue(cartGroups)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('演示轻食店')
    expect(wrapper.text()).toContain('招牌牛肉饭')
    expect(wrapper.text()).toContain('2')
    expect(wrapper.text()).toContain('36')
  })

  it('updates item quantity', async () => {
    getCartItems.mockResolvedValue(cartGroups)
    updateCartItem.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    const quantityInput = wrapper.find('input[type="number"]')
    expect(quantityInput.exists()).toBe(true)
    if (!quantityInput.exists()) return
    await quantityInput.setValue('3')
    await quantityInput.trigger('change')
    await flushPromises()

    expect(updateCartItem).toHaveBeenCalledWith(910001, 3)
  })

  it('deletes one item', async () => {
    getCartItems.mockResolvedValue(cartGroups)
    deleteCartItem.mockResolvedValue(null)

    const wrapper = mountView()
    await flushPromises()
    const deleteButton = wrapper.findAll('button').find((button) => button.text().includes('删除'))
    expect(deleteButton).toBeTruthy()
    if (!deleteButton) return
    await deleteButton.trigger('click')

    expect(deleteCartItem).toHaveBeenCalledWith(910001)
  })

  it('clears a shop cart', async () => {
    getCartItems.mockResolvedValue(cartGroups)
    clearCart.mockResolvedValue(null)

    const wrapper = mountView()
    await flushPromises()
    const clearButton = wrapper.findAll('button').find((button) => button.text().includes('清空'))
    expect(clearButton).toBeTruthy()
    if (!clearButton) return
    await clearButton.trigger('click')

    expect(clearCart).toHaveBeenCalledWith(900001)
  })

  it('reloads cart after update, delete or clear succeeds', async () => {
    getCartItems.mockResolvedValue(cartGroups)
    updateCartItem.mockResolvedValue({})
    deleteCartItem.mockResolvedValue(null)
    clearCart.mockResolvedValue(null)

    const wrapper = mountView()
    await flushPromises()
    getCartItems.mockClear()

    const quantityInput = wrapper.find('input[type="number"]')
    const deleteButton = wrapper.findAll('button').find((button) => button.text().includes('删除'))
    const clearButton = wrapper.findAll('button').find((button) => button.text().includes('清空'))
    expect(quantityInput.exists()).toBe(true)
    expect(deleteButton).toBeTruthy()
    expect(clearButton).toBeTruthy()
    if (!quantityInput.exists() || !deleteButton || !clearButton) return

    await quantityInput.setValue('3')
    await quantityInput.trigger('change')
    await deleteButton.trigger('click')
    await clearButton.trigger('click')
    await flushPromises()

    expect(getCartItems).toHaveBeenCalledTimes(3)
  })

  it('shows empty cart message', async () => {
    getCartItems.mockResolvedValue([])

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('购物车为空')
  })

  it('shows an error message when loading cart fails', async () => {
    getCartItems.mockRejectedValue(new Error('购物车加载失败'))

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('购物车加载失败')
  })

  it('shows unorderable reason when shop cannot receive orders', async () => {
    getCartItems.mockResolvedValue([
      {
        ...cartGroups[0],
        orderable: false,
        unorderableReason: '店铺休息中',
      },
    ])

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('店铺休息中')
  })

  it('shows checkout action for an orderable shop cart', async () => {
    getCartItems.mockResolvedValue(cartGroups)

    const wrapper = mountView()
    await flushPromises()

    const checkoutButton = wrapper.findAll('button').find((button) => button.text().includes('去结算'))
    expect(checkoutButton).toBeTruthy()
    expect(checkoutButton.attributes('disabled')).toBeUndefined()
  })

  it('navigates to checkout for the selected shop', async () => {
    getCartItems.mockResolvedValue(cartGroups)

    const wrapper = mountView()
    await flushPromises()
    const checkoutButton = wrapper.findAll('button').find((button) => button.text().includes('去结算'))
    expect(checkoutButton).toBeTruthy()
    if (!checkoutButton) return
    await checkoutButton.trigger('click')

    expect(routerPush).toHaveBeenCalledWith('/customer/checkout/900001')
  })

  it('does not allow checkout for an unorderable shop cart', async () => {
    getCartItems.mockResolvedValue([
      {
        ...cartGroups[0],
        orderable: false,
        unorderableReason: '店铺休息中',
      },
    ])

    const wrapper = mountView()
    await flushPromises()

    const checkoutButton = wrapper.findAll('button').find((button) => button.text().includes('去结算'))
    expect(checkoutButton).toBeTruthy()
    expect(checkoutButton.attributes('disabled')).toBeDefined()
  })

  it('does not show checkout action for an empty cart', async () => {
    getCartItems.mockResolvedValue([])

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('button').some((button) => button.text().includes('去结算'))).toBe(false)
  })

  it('shows delivery fee and min order amount', async () => {
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 20, deliveryFee: 3 }])

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('配送费')
    expect(wrapper.text()).toContain('3.00')
    expect(wrapper.text()).toContain('起送')
    expect(wrapper.text()).toContain('20.00')
  })

  it('does not allow checkout below min order amount', async () => {
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 50, deliveryFee: 3 }])

    const wrapper = mountView()
    await flushPromises()

    const checkoutButton = wrapper.findAll('button').find((button) => button.text().includes('去结算'))
    expect(checkoutButton).toBeTruthy()
    expect(checkoutButton.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('还差')
    expect(wrapper.text()).toContain('14.00')
  })

  it('allows checkout when reaching min order amount', async () => {
    getCartItems.mockResolvedValue([{ ...cartGroups[0], minOrderAmount: 36, deliveryFee: 3 }])

    const wrapper = mountView()
    await flushPromises()

    const checkoutButton = wrapper.findAll('button').find((button) => button.text().includes('去结算'))
    expect(checkoutButton).toBeTruthy()
    expect(checkoutButton.attributes('disabled')).toBeUndefined()
    expect(wrapper.text()).not.toContain('还差')
  })

  it('falls back to placeholder icon when cart item image fails to load', async () => {
    getCartItems.mockResolvedValue([
      {
        ...cartGroups[0],
        items: [
          {
            ...cartGroups[0].items[0],
            itemImage: 'images/dishes/broken.png',
          },
        ],
      },
    ])

    const wrapper = mountView()
    await flushPromises()

    const img = wrapper.find('.item-image img')
    expect(img.exists()).toBe(true)
    expect(img.attributes('src')).toBe('/images/dishes/broken.png')

    await img.trigger('error')
    expect(wrapper.find('.item-image img').exists()).toBe(false)
    expect(wrapper.find('.item-image svg').exists()).toBe(true)
  })
})

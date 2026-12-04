import { beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { addCartItem } from '../api/cart'
import { claimCoupon } from '../api/coupon'
import Card from './AgentActionCard.vue'

vi.mock('../api/cart')
vi.mock('../api/coupon')
beforeEach(() => vi.resetAllMocks())

function render(card) {
  return mount(Card, { props: { card }, global: { stubs: { RouterLink: RouterLinkStub } } })
}

it('adds every item only after confirmation and links to this shop checkout', async () => {
  const wrapper = render({
    type: 'BUNDLE_CARD', shopId: 7, shopName: '轻食店', originalAmount: 38, payableAmount: 33,
    items: [
      { itemType: 1, itemId: 11, quantity: 2, name: '牛肉饭', dishFlavor: '不辣' },
      { itemType: 2, itemId: 22, quantity: 1, name: '套餐' },
    ],
  })
  expect(addCartItem).not.toHaveBeenCalled()
  expect(wrapper.text()).toContain('33.00')
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(addCartItem).toHaveBeenCalledTimes(2)
  expect(addCartItem).toHaveBeenCalledWith(expect.objectContaining({
    itemType: 1, productId: 11, quantity: 2, dishFlavor: '不辣',
  }))
  expect(addCartItem).toHaveBeenCalledWith(expect.objectContaining({
    itemType: 2, setmealId: 22, quantity: 1,
  }))
  expect(wrapper.text()).toContain('已加入购物车')
  expect(wrapper.getComponent(RouterLinkStub).props('to')).toBe('/customer/checkout/7')
})

it('claims the recommended coupon on click and shows the new state', async () => {
  const wrapper = render({ type: 'COUPON_CLAIM_CARD', templateId: 8, claimed: false })
  expect(claimCoupon).not.toHaveBeenCalled()
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(claimCoupon.mock.calls[0][0]).toBe(8)
  expect(wrapper.text()).toContain('已领取')
})

it('does not offer a second claim for a previously claimed coupon', () => {
  const wrapper = render({ type: 'COUPON_CLAIM_CARD', templateId: 8, claimed: true })
  expect(wrapper.text()).toContain('已领取')
  expect(claimCoupon).not.toHaveBeenCalled()
})

it('opens the recommended shop without adding items or claiming coupons', () => {
  const wrapper = render({ type: 'SHOP_JUMP_CARD', shopId: 7, shopName: '轻食店' })
  expect(wrapper.getComponent(RouterLinkStub).props('to')).toBe('/customer/shops/7')
  expect(addCartItem).not.toHaveBeenCalled()
  expect(claimCoupon).not.toHaveBeenCalled()
})

import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../views/auth/LoginView.vue', () => ({ default: { template: '<div>login</div>' } }))
vi.mock('../views/auth/RegisterView.vue', () => ({ default: { template: '<div>register</div>' } }))
vi.mock('../views/auth/MerchantRegisterView.vue', () => ({ default: { template: '<div>merchant register</div>' } }))
vi.mock('../layouts/CustomerLayout.vue', () => ({ default: { template: '<router-view />' } }))
vi.mock('../layouts/MerchantLayout.vue', () => ({ default: { template: '<router-view />' } }))
vi.mock('../layouts/AdminLayout.vue', () => ({ default: { template: '<router-view />' } }))
vi.mock('../views/admin/CouponTemplateView.vue', () => ({ default: { template: '<div>coupon templates</div>' } }))
vi.mock('../views/merchant/ShopCouponView.vue', () => ({ default: { template: '<div>shop coupons</div>' } }))

import router from './index'

async function expectCustomerRoute(path, leafPath) {
  await router.push(path)
  await flushPromises()

  const current = router.currentRoute.value
  expect(current.path).toBe(path)
  expect(current.matched.at(0)?.path).toBe('/customer')
  expect(current.matched.at(-1)?.path).toBe(leafPath)
}

describe('customer order routes', () => {
  beforeEach(async () => {
    await router.push('/login')
    await flushPromises()
  })

  it('resolves /customer/address', async () => {
    await expectCustomerRoute('/customer/address', '/customer/address')
  })

  it('resolves /customer/food-map under the customer layout', async () => {
    await expectCustomerRoute('/customer/food-map', '/customer/food-map')
  })

  it('resolves /customer/cart', async () => {
    await expectCustomerRoute('/customer/cart', '/customer/cart')
  })

  it('resolves /customer/checkout/:shopId', async () => {
    await expectCustomerRoute('/customer/checkout/900001', '/customer/checkout/:shopId')
    expect(router.currentRoute.value.params.shopId).toBe('900001')
  })

  it('resolves /customer/orders', async () => {
    await expectCustomerRoute('/customer/orders', '/customer/orders')
  })

  it('resolves /customer/orders/:id', async () => {
    await expectCustomerRoute('/customer/orders/990001', '/customer/orders/:id')
    expect(router.currentRoute.value.params.id).toBe('990001')
  })

  it.each([
    ['/customer/orders/990001/refund', '/customer', 'customer-refund', 'customer'],
    ['/merchant/orders/990001/refund', '/merchant', 'merchant-refund', 'merchant'],
    ['/admin/refunds/990001', '/admin', 'platform-refund', 'platform'],
  ])('loads the standalone refund page under the correct layout for %s', async (path, layout, name, audience) => {
    await router.push(path)
    await flushPromises()

    const current = router.currentRoute.value
    expect(current.name).toBe(name)
    expect(current.params.id).toBe('990001')
    expect(current.matched[0].path).toBe(layout)
    expect(current.matched.at(-1).props.default).toEqual({ audience })
  })

  it('resolves /customer/coupons', async () => {
    await expectCustomerRoute('/customer/coupons', '/customer/coupons')
  })

  it('resolves /admin/coupon-templates', async () => {
    await router.push('/admin/coupon-templates')
    await flushPromises()

    const current = router.currentRoute.value
    expect(current.path).toBe('/admin/coupon-templates')
    expect(current.matched.at(0)?.path).toBe('/admin')
  })

  it('resolves /merchant/coupons', async () => {
    await router.push('/merchant/coupons')
    await flushPromises()

    const current = router.currentRoute.value
    expect(current.path).toBe('/merchant/coupons')
    expect(current.matched.at(0)?.path).toBe('/merchant')
  })
})

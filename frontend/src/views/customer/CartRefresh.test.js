import { flushPromises, mount } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import { getCartItems } from '../../api/cart'
import CartView from './CartView.vue'

vi.mock('../../api/cart', () => ({
  getCartItems: vi.fn(),
  updateCartItem: vi.fn(),
  deleteCartItem: vi.fn(),
  clearCart: vi.fn(),
}))

it('修改数量和删除另一件商品后，较晚返回的旧购物车不会恢复已删除的商品', async () => {
  const noodles = { id: 1, itemName: '汤面', quantity: 1, available: true }
  const soup = { id: 2, itemName: '例汤', quantity: 1, available: true }
  const group = { shopId: 1, shopName: '面馆', orderable: true }
  const updatedNoodles = { ...noodles, quantity: 2 }
  let resolvePrevious
  getCartItems
    .mockResolvedValueOnce([{ ...group, items: [noodles, soup] }])
    .mockImplementationOnce(() => new Promise((resolve) => {
      resolvePrevious = resolve
    }))
    .mockResolvedValueOnce([{ ...group, items: [updatedNoodles] }])

  const view = mount(CartView, { global: { stubs: { ElEmpty: true } } })
  await flushPromises()
  await view.get('button[aria-label="增加数量"]').trigger('click')
  await flushPromises()
  expect(getCartItems).toHaveBeenCalledTimes(2)

  await view.findAll('.cart-item')[1].get('button.remove').trigger('click')
  await flushPromises()
  expect(view.text()).not.toContain('例汤')

  resolvePrevious([{ ...group, items: [updatedNoodles, soup] }])
  await flushPromises()
  expect(view.text()).not.toContain('例汤')
  expect(view.get('input[type="number"]').element.value).toBe('2')
})

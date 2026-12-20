import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import router from '../../router'
import * as api from '../../api/agent'
import { getCartItems } from '../../api/cart'
import { getMyCoupons } from '../../api/coupon'
import AssistantView from './AssistantView.vue'
import CustomerLayout from '../../layouts/CustomerLayout.vue'
import AgentFloatingDock from '../../components/AgentFloatingDock.vue'

vi.mock('../../api/agent')
vi.mock('../../api/cart')
vi.mock('../../api/coupon')

describe('顾客点餐助手入口', () => {
  it('resolves the full-page route under the customer layout', async () => {
    const route = router.resolve('/customer/assistant')
    expect(route.matched[0].components.default).toBe(CustomerLayout)
    expect((await route.matched.at(-1).components.default()).default).toBe(AssistantView)
  })

  it('provides both the global dock and navigation link on shop pages', async () => {
    await router.push('/customer/shops/7')
    const wrapper = mount(CustomerLayout, {
      global: { plugins: [router], stubs: { RouterView: true, AgentFloatingDock: true } },
    })
    expect(wrapper.findComponent(AgentFloatingDock).exists()).toBe(true)
    expect(wrapper.find('a[href="/customer/assistant"]').exists()).toBe(true)
  })

  it('shows empty state, suggestions and customer cart and coupon summaries', async () => {
    api.getAgentStatus.mockResolvedValue({
      configured: true, model: 'qwen-plus', suggestedPrompts: ['看看我购物车'],
    })
    api.getAgentHistory.mockResolvedValue([])
    getCartItems.mockResolvedValue([])
    getMyCoupons.mockResolvedValue([])
    const wrapper = mount(AssistantView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.text()).toContain('CURATED CRAVINGS')
    expect(wrapper.text()).toContain('今天想吃点什么')
    expect(wrapper.text()).toContain('看看我购物车')
    expect(getCartItems).toHaveBeenCalled()
    expect(getMyCoupons).toHaveBeenCalled()
  })

  it('renders cleanly in non-secure HTTP contexts without crypto.randomUUID and hides floating dock on checkout', async () => {
    const originalRandomUUID = globalThis.crypto?.randomUUID
    if (globalThis.crypto) {
      Object.defineProperty(globalThis.crypto, 'randomUUID', {
        value: undefined,
        configurable: true,
      })
    }
    try {
      sessionStorage.removeItem('agent-session')
      api.getAgentStatus.mockResolvedValue({
        configured: true,
        model: 'qwen-plus',
        suggestedPrompts: ['推荐午餐'],
      })
      api.getAgentHistory.mockResolvedValue([
        {
          role: 'assistant',
          content: '可以领这张券',
          cards: [{ type: 'COUPON_CLAIM_CARD', templateId: 9, name: '满减券', threshold: 20, amount: 5 }],
        },
      ])
      getCartItems.mockResolvedValue([])
      getMyCoupons.mockResolvedValue([])
      const wrapper = mount(AssistantView, { global: { plugins: [router] } })
      await flushPromises()
      expect(wrapper.find('main').exists()).toBe(false)
      expect(wrapper.text()).toContain('可以领这张券')

      await router.push('/customer/checkout/900001')
      const layoutWrapper = mount(CustomerLayout, {
        global: { plugins: [router], stubs: { RouterView: true, AgentFloatingDock: true } },
      })
      expect(layoutWrapper.findComponent(AgentFloatingDock).exists()).toBe(false)
    } finally {
      if (globalThis.crypto) {
        Object.defineProperty(globalThis.crypto, 'randomUUID', {
          value: originalRandomUUID,
          configurable: true,
        })
      }
    }
  })
})

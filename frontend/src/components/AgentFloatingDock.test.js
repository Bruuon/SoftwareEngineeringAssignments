import { beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import * as api from '../api/agent'
import Dock from './AgentFloatingDock.vue'

vi.mock('../api/agent')
const prompts = ['推荐轻食', '看看红包', '免配送费', '分析购物车']

async function openDock(configured, path = '/customer/shops/7') {
  api.getAgentStatus.mockResolvedValue({ configured, model: 'qwen-plus', suggestedPrompts: prompts })
  api.getAgentHistory.mockResolvedValue([])
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/customer/shops/:shopId', component: Dock },
      { path: '/customer/assistant', component: Dock },
    ],
  })
  await router.push(path)
  const wrapper = mount(Dock, { global: { plugins: [router] } })
  await button(wrapper, '点餐助手').trigger('click')
  await flushPromises()
  return wrapper
}

function button(wrapper, label) {
  const result = wrapper.findAll('button').find(node =>
    node.text().includes(label) || node.attributes('aria-label')?.includes(label),
  )
  expect(result, '应显示按钮「' + label + '」').toBeDefined()
  return result
}

beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
})

it('explains a blank API key and displays the four starter prompts', async () => {
  const wrapper = await openDock(false)
  expect(wrapper.text()).toContain('DASHSCOPE_API_KEY')
  for (const prompt of prompts) {
    expect(wrapper.text()).toContain(prompt)
  }
  expect(api.sendAgentMessage).not.toHaveBeenCalled()
})

it('submits shop context and displays the reply and tool trace', async () => {
  api.sendAgentMessage.mockResolvedValue({
    sessionId: 'lunch', reply: '试试牛肉饭', toolTraces: ['已检索菜单'], cards: [],
  })
  const wrapper = await openDock(true)
  expect(wrapper.text()).toContain('当前店铺上下文已关联')
  await wrapper.get('textarea, input[type="text"]').setValue('推荐午餐')
  await button(wrapper, '发送').trigger('click')
  await flushPromises()
  expect(api.sendAgentMessage).toHaveBeenCalledWith(expect.any(String), {
    message: '推荐午餐', currentShopId: 7,
  })
  expect(wrapper.text()).toContain('试试牛肉饭')
  expect(wrapper.text()).toContain('已检索菜单')
})

it('starts a new conversation and removes the previous history', async () => {
  const wrapper = await openDock(true)
  api.sendAgentMessage.mockResolvedValue({ reply: '旧回答', cards: [], toolTraces: [] })
  await wrapper.get('textarea, input[type="text"]').setValue('旧问题')
  await button(wrapper, '发送').trigger('click')
  await flushPromises()
  const [session] = api.sendAgentMessage.mock.calls[0]
  await button(wrapper, '新对话').trigger('click')
  await flushPromises()
  expect(api.clearAgentSession).toHaveBeenCalledWith(session)
  expect(wrapper.text()).not.toContain('旧回答')
})

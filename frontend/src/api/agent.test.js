import { beforeEach, expect, it, vi } from 'vitest'
import request from '../utils/request'
import {
  clearAgentSession,
  getAgentHistory,
  getAgentStatus,
  sendAgentMessage,
} from './agent'

vi.mock('../utils/request', () => ({
  default: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
}))

beforeEach(() => vi.clearAllMocks())

it('loads configuration and conversation starters', async () => {
  request.get.mockResolvedValue({ configured: false })
  expect(await getAgentStatus()).toEqual({ configured: false })
  expect(request.get).toHaveBeenCalledWith('/agent/status')
})

it('loads the requested session history', async () => {
  await getAgentHistory('lunch')
  expect(request.get).toHaveBeenCalledWith('/agent/sessions/lunch/messages')
})

it('sends text and the currently viewed shop', async () => {
  const data = { message: '这家店推荐什么', currentShopId: 7 }
  await sendAgentMessage('lunch', data)
  expect(request.post).toHaveBeenCalledWith('/agent/sessions/lunch/messages', data)
})

it('deletes only the selected session', async () => {
  await clearAgentSession('lunch')
  expect(request.delete).toHaveBeenCalledWith('/agent/sessions/lunch')
})

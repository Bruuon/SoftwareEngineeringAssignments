import request from '../utils/request'

const sessionPath = (id) => '/agent/sessions/' + encodeURIComponent(id)

export const getAgentStatus = () => request.get('/agent/status')
export const getAgentHistory = (id) => request.get(sessionPath(id) + '/messages')
export const sendAgentMessage = (id, data) => request.post(sessionPath(id) + '/messages', data)
export const clearAgentSession = (id) => request.delete(sessionPath(id))

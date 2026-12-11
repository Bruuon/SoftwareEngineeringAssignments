import { describe, expect, it } from 'vitest'
import request from './request'

/**
 * 模拟后端响应，不会真正发送HTTP请求。
 *
 * data：模拟的响应体
 * status：模拟的HTTP状态码，默认是200
 */
function createAdapter(data, status = 200) {
    return async (config) => ({
        data,
        status,
        statusText: status === 204 ? 'No Content' : 'OK',
        headers: {},
        config,
    })
}

describe('request response handling', () => {
    /**
     * 示例测试：
     * 后端返回code=1时，页面应该直接获得Result中的data。
     */
    it('returns data when the backend result is successful', async () => {
        const result = await request.get('/test', {
            adapter: createAdapter({
                code: 1,
                msg: '操作成功',
                data: {
                    id: 1,
                    name: '测试用户',
                },
            }),
        })

        expect(result).toEqual({
            id: 1,
            name: '测试用户',
        })
    })

    /**
     * 后端返回code=0、msg=库存不足时，请求应该抛出对应错误。
     */
    it('throws the backend message when the business result fails', async () => {
        await expect(
            request.get('/test', {
                adapter: createAdapter({
                    code: 0,
                    msg: '库存不足',
                    data: null,
                }),
            }),
        ).rejects.toThrow('库存不足')
    })

    it('surfaces the gateway message when a request is rate limited', async () => {
        const response = { status: 429, data: { code: 0, msg: '系统繁忙', data: null } }
        const error = Object.assign(new Error('Request failed with status code 429'), { response })
        const adapter = async () => {
            throw error
        }

        await expect(request.post('/auth/login', {}, { adapter })).rejects.toThrow('系统繁忙')
    })

    /**
     * HTTP状态码为204时，最终结果应该是null。
     */
    it('returns null for a 204 response', async () => {
        const result = await request.get('/test', {
            adapter: createAdapter(null, 204),
        })

        expect(result).toBeNull()
    })
})

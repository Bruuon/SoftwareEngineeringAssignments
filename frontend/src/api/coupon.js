import request from '@/utils/request'

// 金额单位约定：/coupons、/orders/coupon-options 返回元；/coupon-templates 系列返回模板实体，金额是分（页面用 utils/coupon 的 fenToYuan 转换）

// 顾客侧
export const getMyCoupons = (tab) => request.get('/coupons', { params: { tab } })
export const claimCoupon = (templateId, requestId) => request.post('/coupons/claims', { templateId, requestId })
export const inflateCoupon = (code, requestId, taskType) =>
  request.post(`/coupons/${code}/inflations`, { requestId, taskType })
export const getCouponOptions = (shopId) => request.get('/orders/coupon-options', { params: { shopId } })
export const getClaimableTemplates = (shopId) => request.get('/coupon-templates/claimable', { params: { shopId } })

// 运营侧（管理员不传 shopId 看全部；商家必须传自己的 shopId）
export const getCouponTemplates = (status, shopId) => request.get('/coupon-templates', { params: { status, shopId } })
export const createCouponTemplate = (data) => request.post('/coupon-templates', data)
export const changeTemplateStatus = (id, status) => request.put(`/coupon-templates/${id}/status`, { status })
export const triggerCouponRecall = () => request.post('/coupon-recalls')

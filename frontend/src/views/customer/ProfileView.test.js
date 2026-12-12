import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import { routeLocationKey, routerKey } from 'vue-router'
import router from '../../router'
import CustomerLayout from '../../layouts/CustomerLayout.vue'
import ProfileView from './ProfileView.vue'
import { getCurrentUser, updateCurrentUser } from '../../api/user'

vi.mock('../../api/user', () => ({
  getCurrentUser: vi.fn(),
  updateCurrentUser: vi.fn(),
  register: vi.fn(),
}))

vi.mock('element-plus', async () => {
  const actual = await vi.importActual('element-plus')
  return {
    ...actual,
    ElMessage: {
      success: vi.fn(),
      error: vi.fn(),
    },
  }
})

function mountProfile(routeQuery = {}) {
  return mount(ProfileView, {
    global: {
      stubs: {
        WalletPanel: { template: '<div class="wallet-panel-stub">虚拟钱包面板</div>' },
        CouponView: { template: '<div class="coupon-view-stub">我的红包面板</div>' },
        PointView: { template: '<div class="point-view-stub">我的积分面板</div>' },
        PointMallView: { template: '<div class="point-mall-stub">积分商城</div>' },
        AddressView: { template: '<div class="address-view-stub">收货地址面板</div>' },
        ChangePasswordDialog: {
          props: ['modelValue'],
          template: '<div v-if="modelValue" class="password-dialog-stub">修改密码弹窗</div>',
        },
      },
      provide: {
        [routeLocationKey]: { query: routeQuery },
        [routerKey]: { replace: vi.fn().mockResolvedValue() },
      },
    },
  })
}

describe('顾客顶栏收拢与个人中心集成', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.setItem('loginUser', JSON.stringify({ account: '13900000001' }))
    getCurrentUser.mockResolvedValue({
      id: 1,
      phone: '13900000001',
      nickname: '小饿同学',
      gender: 1,
      status: 1,
    })
    updateCurrentUser.mockResolvedValue({})
  })

  it('路由在 CustomerLayout 下注册 /customer/profile，且顶栏收拢不再平铺钱包、红包、地址', async () => {
    const resolved = router.resolve('/customer/profile')
    expect(resolved.matched[0]?.components?.default).toBe(CustomerLayout)
    expect((await resolved.matched.at(-1)?.components?.default?.())?.default).toBe(ProfileView)

    await router.push('/customer/profile')
    await flushPromises()

    const layout = mount(CustomerLayout, {
      global: {
        plugins: [router],
        stubs: { RouterView: true, AgentFloatingDock: true },
      },
    })

    const nav = layout.get('nav.customer-nav')
    expect(nav.text()).toContain('个人中心')
    expect(nav.text()).not.toContain('我的钱包')
    expect(nav.text()).not.toContain('我的红包')
    expect(nav.text()).not.toContain('收货地址')

    const profileLink = nav.get('a[href="/customer/profile"]')
    expect(profileLink.classes()).toContain('active')

    // 访问原有子路径时顶栏同样高亮在“个人中心”
    await router.push('/customer/wallet')
    await flushPromises()
    expect(nav.get('a[href="/customer/profile"]').classes()).toContain('active')
  })

  it('个人中心展示用户资料，并支持在同一页面内切换钱包、红包、收货地址与个人资料', async () => {
    await router.push('/customer/profile')
    const wrapper = mountProfile()
    await flushPromises()

    expect(getCurrentUser).toHaveBeenCalled()
    expect(wrapper.text()).toContain('小饿同学')
    expect(wrapper.text()).toContain('13900000001')

    // 默认显示我的钱包面板
    expect(wrapper.find('.wallet-panel-stub').exists()).toBe(true)

    // 切换到我的红包
    const tabs = wrapper.findAll('[role="tab"]')
    const couponTab = tabs.find((t) => t.text().includes('我的红包'))
    expect(couponTab).toBeTruthy()
    await couponTab.trigger('click')
    expect(wrapper.find('.coupon-view-stub').exists()).toBe(true)

    // 切换到收货地址
    const addressTab = tabs.find((t) => t.text().includes('收货地址'))
    expect(addressTab).toBeTruthy()
    await addressTab.trigger('click')
    expect(wrapper.find('.address-view-stub').exists()).toBe(true)
  })

  it('从个人中心打开我的积分，也可从带 tab 的链接直接进入', async () => {
    const wrapper = mountProfile()
    const tab = wrapper.findAll('[role="tab"]').find((item) => item.text() === '我的积分')
    expect(tab).toBeTruthy()
    await tab.trigger('click')
    expect(wrapper.find('.point-view-stub').exists()).toBe(true)

    const linked = mountProfile({ tab: 'points' })
    expect(linked.find('.point-view-stub').exists()).toBe(true)
  })

  it('在个人中心提供积分商城入口', async () => {
    const wrapper = mountProfile()
    const tab = wrapper.findAll('[role="tab"]').find((item) => item.text() === '积分商城')
    expect(tab).toBeTruthy()
    await tab.trigger('click')
    expect(wrapper.find('.point-mall-stub').exists()).toBe(true)
  })

  it('个人资料分区支持修改昵称和性别，并可唤起修改密码弹窗', async () => {
    await router.push('/customer/profile?tab=account')
    const wrapper = mountProfile({ tab: 'account' })
    await flushPromises()

    const tabs = wrapper.findAll('[role="tab"]')
    const accountTab = tabs.find((t) => t.text().includes('个人资料'))
    expect(accountTab).toBeTruthy()
    await accountTab.trigger('click')

    const nicknameInput = wrapper.get('input[aria-label="昵称"]')
    await nicknameInput.setValue('北洋美食家')

    const saveBtn = wrapper.findAll('button').find((b) => b.text().includes('保存资料'))
    expect(saveBtn).toBeTruthy()
    await saveBtn.trigger('click')
    await flushPromises()

    expect(updateCurrentUser).toHaveBeenCalledWith(
      expect.objectContaining({ nickname: '北洋美食家' }),
    )
    expect(ElMessage.success).toHaveBeenCalledWith('个人资料已更新')

    const pwdBtn = wrapper.findAll('button').find((b) => b.text().includes('修改密码'))
    expect(pwdBtn).toBeTruthy()
    await pwdBtn.trigger('click')
    expect(wrapper.find('.password-dialog-stub').exists()).toBe(true)
  })
})

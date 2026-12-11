import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import { changePassword } from '@/api/auth'
import SessionActions from './SessionActions.vue'
import ChangePasswordDialog from './ChangePasswordDialog.vue'

const push = vi.fn()

vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
}))

vi.mock('@/api/auth', () => ({
  changePassword: vi.fn(),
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

const dialogStub = {
  props: ['modelValue', 'title'],
  emits: ['update:modelValue'],
  template: '<div v-if="modelValue" class="dialog-stub"><slot /><slot name="footer" /></div>',
}

const formStub = {
  template: '<form @submit.prevent><slot /></form>',
  methods: {
    validate: () => Promise.resolve(true),
    clearValidate: () => {},
  },
}

describe('修改密码入口与弹窗', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.setItem('loginUser', JSON.stringify({ account: '13800138000' }))
  })

  it('SessionActions 提供修改密码按钮并能打开弹窗', async () => {
    const wrapper = mount(SessionActions, {
      props: { fallback: '顾客', loginPath: '/login' },
      global: {
        stubs: {
          ElDialog: dialogStub,
          ElForm: formStub,
          ElFormItem: { template: '<div><slot /></div>' },
          ElButton: { template: '<button type="button" @click="$emit(\'click\')"><slot /></button>' },
        },
      },
    })

    expect(wrapper.find('.dialog-stub').exists()).toBe(false)
    await wrapper.get('button[aria-label="修改密码"]').trigger('click')
    expect(wrapper.find('.dialog-stub').exists()).toBe(true)
  })

  it('修改密码成功后调用接口、清理会话并跳转对应登录页', async () => {
    changePassword.mockResolvedValue({})

    const wrapper = mount(ChangePasswordDialog, {
      props: { modelValue: true, loginPath: '/admin/login' },
      global: {
        stubs: {
          ElDialog: dialogStub,
          ElForm: formStub,
          ElFormItem: { template: '<div><slot /></div>' },
          ElButton: { template: '<button type="button" @click="$emit(\'click\')"><slot /></button>' },
        },
      },
    })

    const inputs = wrapper.findAll('input')
    expect(inputs).toHaveLength(3)
    await inputs[0].setValue('old123456')
    await inputs[1].setValue('new654321')
    await inputs[2].setValue('new654321')

    const confirmBtn = wrapper.findAll('button').find((b) => b.text() === '确认修改')
    await confirmBtn.trigger('click')
    await flushPromises()

    expect(changePassword).toHaveBeenCalledWith({
      oldPassword: 'old123456',
      newPassword: 'new654321',
    })
    expect(sessionStorage.getItem('loginUser')).toBeNull()
    expect(ElMessage.success).toHaveBeenCalledWith('密码修改成功，请重新登录')
    expect(push).toHaveBeenCalledWith('/admin/login')
  })
})

import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import DishManageView from './DishManageView.vue'
import request from '../../utils/request'
import { getMerchantShopList } from '../../api/shop'

vi.mock('../../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}))

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

const shops = [{ id: 800001, shopName: '演示轻食店' }]
const categories = [{ id: 900001, name: '热销推荐' }]
const dishes = [
  {
    id: 700001,
    name: '招牌牛肉饭',
    categoryId: 900001,
    price: 18,
    stock: 100,
    status: 1,
    image: '/uploads/images/old.png',
  },
]

const RowScope = {
  props: ['row'],
  provide() {
    return { row: this.row }
  },
  render() {
    return h('div', this.$slots.default())
  },
}

const ElTable = {
  props: ['data'],
  render() {
    return h('div', (this.data || []).map((row) => h(RowScope, { row, key: row.id }, () => this.$slots.default())))
  },
}

const ElTableColumn = {
  inject: ['row'],
  render() {
    return h('div', this.$slots.default ? this.$slots.default({ row: this.row }) : null)
  },
}

function mountView() {
  return mount(DishManageView, {
    global: {
      directives: { loading: {} },
      stubs: {
        ElTable,
        ElTableColumn,
        ElTag: { template: '<span><slot /></span>' },
        ElIcon: { template: '<span><slot /></span>' },
        Search: { template: '<span />' },
        ElButton: {
          props: ['disabled'],
          emits: ['click'],
          template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>',
        },
        ElDialog: {
          props: ['modelValue'],
          template: '<div v-if="modelValue"><slot /><slot name="footer" /></div>',
        },
        ElForm: { template: '<form @submit.prevent><slot /></form>' },
        ElFormItem: {
          props: ['label'],
          template: '<label :data-label="label"><slot /></label>',
        },
        ElInput: {
          props: ['modelValue', 'placeholder'],
          emits: ['update:modelValue'],
          template: '<input :placeholder="placeholder" :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
        },
        ElInputNumber: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<input type="number" :value="modelValue" @input="$emit(\'update:modelValue\', Number($event.target.value))" />',
        },
        ElSelect: {
          props: ['modelValue', 'placeholder'],
          emits: ['update:modelValue', 'change'],
          template: `
            <select
              :aria-label="placeholder"
              :value="modelValue ?? ''"
              @change="$emit('update:modelValue', Number($event.target.value)); $emit('change', Number($event.target.value))"
            >
              <slot />
            </select>
          `,
        },
        ElOption: {
          props: ['label', 'value'],
          template: '<option :value="value">{{ label }}</option>',
        },
        ElUpload: {
          props: ['disabled'],
          emits: ['change'],
          template: `
            <div>
              <input
                type="file"
                :disabled="disabled"
                @change="$emit('change', { raw: $event.target.files[0] })"
              />
              <slot />
            </div>
          `,
        },
      },
    },
  })
}

function mockLoadedPage() {
  getMerchantShopList.mockResolvedValue(shops)
  request.get.mockImplementation((url) => {
    if (url === '/shops/800001/categories') return Promise.resolve(categories)
    if (url === '/shops/800001/products') return Promise.resolve(dishes)
    return Promise.resolve(null)
  })
}

function buttonByText(wrapper, text) {
  const found = wrapper.findAll('button').find((button) => button.text().includes(text))
  expect(found).toBeTruthy()
  return found
}

async function fillRequiredFields(wrapper) {
  await wrapper.find('input[placeholder="请输入菜品名称"]').setValue('新品菜品')
  await wrapper.find('select[aria-label="请选择分类"]').setValue('900001')
  const numbers = wrapper.findAll('input[type="number"]')
  await numbers[0].setValue('12')
  await numbers[1].setValue('20')
}

async function selectFile(wrapper, file) {
  const input = wrapper.find('input[type="file"]')
  expect(input.exists()).toBe(true)
  Object.defineProperty(input.element, 'files', {
    value: [file],
    configurable: true,
  })
  await input.trigger('change')
}

describe('DishManageView image upload', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockLoadedPage()
  })

  it('uploads a local image, previews it, and includes image in create payload', async () => {
    request.post.mockImplementation((url) => {
      if (url === '/files/images') return Promise.resolve('/uploads/images/new.png')
      return Promise.resolve({ id: 700002 })
    })

    const wrapper = mountView()
    await flushPromises()
    await buttonByText(wrapper, '新建菜品').trigger('click')

    expect(buttonByText(wrapper, '选择图片').exists()).toBe(true)

    const file = new File(['image-bytes'], 'dish.webp', { type: 'image/webp' })
    await selectFile(wrapper, file)
    await flushPromises()

    expect(request.post).toHaveBeenCalledWith('/files/images', expect.any(FormData))
    const formData = request.post.mock.calls.find(([url]) => url === '/files/images')[1]
    expect(formData.get('file')).toBe(file)
    expect(wrapper.find('img[alt="菜品图片预览"]').attributes('src')).toBe('/uploads/images/new.png')

    await fillRequiredFields(wrapper)
    await buttonByText(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(request.post).toHaveBeenCalledWith('/merchant/shops/800001/products', expect.objectContaining({
      image: '/uploads/images/new.png',
    }))
  })

  it('includes uploaded image in update payload', async () => {
    request.post.mockResolvedValue('/uploads/images/replaced.jpg')
    request.patch.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    await buttonByText(wrapper, '修改').trigger('click')
    await selectFile(wrapper, new File(['jpg'], 'replace.jpg', { type: 'image/jpeg' }))
    await flushPromises()
    await buttonByText(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(request.patch).toHaveBeenCalledWith('/merchant/products/700001', expect.objectContaining({
      image: '/uploads/images/replaced.jpg',
    }))
  })

  it('rejects non-images and files over 5MB before upload', async () => {
    const wrapper = mountView()
    await flushPromises()
    await buttonByText(wrapper, '新建菜品').trigger('click')

    await selectFile(wrapper, new File(['text'], 'dish.txt', { type: 'text/plain' }))
    await flushPromises()
    expect(wrapper.text()).toContain('只能选择 jpg、jpeg、png、webp 图片')
    expect(request.post).not.toHaveBeenCalledWith('/files/images', expect.any(FormData))

    const largeFile = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'large.png', { type: 'image/png' })
    await selectFile(wrapper, largeFile)
    await flushPromises()
    expect(wrapper.text()).toContain('图片大小不能超过5MB')
    expect(request.post).not.toHaveBeenCalledWith('/files/images', expect.any(FormData))
  })

  it('shows upload errors without replacing the current image', async () => {
    request.post.mockRejectedValue(new Error('上传服务异常'))

    const wrapper = mountView()
    await flushPromises()
    await buttonByText(wrapper, '修改').trigger('click')
    expect(wrapper.find('img[alt="菜品图片预览"]').attributes('src')).toBe('/uploads/images/old.png')

    await selectFile(wrapper, new File(['png'], 'broken.png', { type: 'image/png' }))
    await flushPromises()

    expect(wrapper.text()).toContain('上传服务异常')
    expect(wrapper.find('img[alt="菜品图片预览"]').attributes('src')).toBe('/uploads/images/old.png')
  })
})

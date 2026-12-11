<template>
  <el-dialog
    :model-value="modelValue"
    title="修改密码"
    width="420px"
    append-to-body
    destroy-on-close
    @update:model-value="handleVisibility"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      @submit.prevent="handleSubmit"
    >
      <el-form-item label="原密码" prop="oldPassword">
        <MomentsPasswordInput
          v-model="form.oldPassword"
          placeholder="请输入原密码"
          autocomplete="current-password"
          :disabled="submitting"
        />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <MomentsPasswordInput
          v-model="form.newPassword"
          placeholder="请输入 6-20 位新密码"
          autocomplete="new-password"
          show-strength
          :disabled="submitting"
        />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <MomentsPasswordInput
          v-model="form.confirmPassword"
          placeholder="请再次输入新密码"
          autocomplete="new-password"
          :disabled="submitting"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="dialog-actions">
        <el-button :disabled="submitting" @click="close">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确认修改</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changePassword } from '@/api/auth'
import MomentsPasswordInput from '@/components/moments/MomentsPasswordInput.vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  loginPath: { type: String, default: '/login' },
})
const emit = defineEmits(['update:modelValue'])

const router = useRouter()
const formRef = ref(null)
const submitting = ref(false)
const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const rules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度必须在6-20位之间', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value && value === form.oldPassword) {
          callback(new Error('新密码不能与原密码相同'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

function resetForm() {
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate?.()
}

watch(
  () => props.modelValue,
  (visible) => {
    if (!visible) {
      resetForm()
    }
  },
)

function handleVisibility(value) {
  emit('update:modelValue', value)
}

function close() {
  emit('update:modelValue', false)
}

async function handleSubmit() {
  if (submitting.value) {
    return
  }
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }

  submitting.value = true
  try {
    await changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
    })
    sessionStorage.removeItem('loginUser')
    ElMessage.success('密码修改成功，请重新登录')
    close()
    router.push(props.loginPath)
  } catch {
    // 错误提示已由请求拦截器统一弹出
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>

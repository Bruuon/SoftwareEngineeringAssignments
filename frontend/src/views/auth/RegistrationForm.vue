<template>
  <AuthCard :eyebrow="merchant ? 'MERCHANT STUDIO' : 'DISCOVER & ORDER'" :title="title">
    <MomentsLeafTabs
      :model-value="merchant ? '/merchant/register' : '/register'"
      :options="roles"
      aria-label="注册身份"
      @change="router.push($event)"
    />
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      @submit.prevent="submit"
    >
      <el-form-item label="手机号" prop="phone" for="phone">
        <el-input
          id="phone"
          v-model="form.phone"
          name="phone"
          autocomplete="tel"
          inputmode="tel"
          placeholder="请输入 11 位手机号"
        />
      </el-form-item>
      <el-form-item label="密码" prop="password" for="password">
        <MomentsPasswordInput
          id="password"
          v-model="form.password"
          show-strength
          name="password"
          autocomplete="new-password"
          placeholder="密码（6-20位）"
        />
      </el-form-item>
      <template v-if="merchant">
        <el-form-item label="商家名称" prop="merchantName" for="merchant-name">
          <el-input
            id="merchant-name"
            v-model="form.merchantName"
            name="merchantName"
            autocomplete="organization"
            placeholder="请输入商家名称"
          />
        </el-form-item>
        <el-form-item label="联系人姓名" prop="contactName" for="contact-name">
          <el-input
            id="contact-name"
            v-model="form.contactName"
            name="contactName"
            autocomplete="name"
            placeholder="请输入联系人姓名"
          />
        </el-form-item>
      </template>
      <el-form-item v-else label="昵称" prop="nickname" for="nickname">
        <el-input
          id="nickname"
          v-model="form.nickname"
          name="nickname"
          autocomplete="nickname"
          placeholder="请输入昵称"
        />
      </el-form-item>
      <el-button class="auth-submit" type="primary" native-type="submit" :loading="loading">
        {{ merchant ? '提交入驻申请' : '注册' }}
      </el-button>
    </el-form>
    <template #links>
      <RouterLink :to="loginPath">已有账号？去登录</RouterLink>
    </template>
  </AuthCard>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/user'
import { registerMerchant } from '@/api/merchant'
import MomentsLeafTabs from '@/components/moments/MomentsLeafTabs.vue'
import MomentsPasswordInput from '@/components/moments/MomentsPasswordInput.vue'
import AuthCard from '@/components/ui/AuthCard.vue'

const props = defineProps({ merchant: Boolean })
const roles = [
  { label: '顾客', value: '/register' },
  { label: '商家', value: '/merchant/register' },
]
const title = props.merchant ? '商家入驻' : '顾客注册'
const loginPath = props.merchant ? '/login?role=MERCHANT' : '/login'
const route = useRoute()
const router = useRouter()
const formRef = ref(null)
const loading = ref(false)
const form = reactive({
  phone: props.merchant && typeof route.query.phone === 'string' ? route.query.phone : '',
  password: '',
  ...(props.merchant ? { merchantName: '', contactName: '' } : { nickname: '', gender: 0 }),
})

const rules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    {
      pattern: /^1[3-9]\d{9}$/,
      transform: (value) => value?.trim(),
      message: '请输入 11 位手机号',
      trigger: 'blur',
    },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度必须在 6-20 位之间', trigger: 'blur' },
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  merchantName: [{ required: true, message: '请输入商家名称', trigger: 'blur' }],
  contactName: [{ required: true, message: '请输入联系人姓名', trigger: 'blur' }],
}

async function submit() {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const valid = await formRef.value.validate().catch(() => false)
    if (!valid) {
      return
    }

    if (props.merchant) {
      await registerMerchant(form)
      ElMessage.success('注册成功，等待管理员审核')
    } else {
      await register(form)
      ElMessage.success('注册成功，请登录')
    }
    router.push(loginPath)
  } catch (error) {
    ElMessage.error(error.message || '注册失败')
  } finally {
    loading.value = false
  }
}
</script>

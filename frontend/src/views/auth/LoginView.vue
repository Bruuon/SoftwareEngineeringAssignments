<template>
  <AuthCard eyebrow="DISCOVER & ORDER" title="登录">
    <MomentsLeafTabs v-model="form.role" :options="roles" aria-label="登录身份" />
    <el-form :model="form" label-position="top" @submit.prevent="handleLogin">
      <el-form-item label="手机号 / 账号" for="account">
        <el-input
          id="account"
          v-model="form.account"
          name="account"
          autocomplete="username"
          placeholder="手机号 / 账号"
        />
      </el-form-item>
      <el-form-item label="密码" for="password">
        <MomentsPasswordInput
          id="password"
          v-model="form.password"
          name="password"
          autocomplete="current-password"
          placeholder="请输入密码"
        />
      </el-form-item>
      <el-button class="auth-submit" type="primary" native-type="submit" :loading="loading">
        登录
      </el-button>
    </el-form>
    <template #links>
      <RouterLink to="/register">顾客注册</RouterLink>
      <RouterLink to="/merchant/register">商家入驻</RouterLink>
      <RouterLink to="/admin/login"><AppIcon name="shield" :size="14" />管理员登录</RouterLink>
    </template>
  </AuthCard>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { login } from '@/api/auth'
import MomentsLeafTabs from '@/components/moments/MomentsLeafTabs.vue'
import MomentsPasswordInput from '@/components/moments/MomentsPasswordInput.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import AuthCard from '@/components/ui/AuthCard.vue'

const roles = [
  { label: '顾客', value: 'CUSTOMER' },
  { label: '商家', value: 'MERCHANT' },
]
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const form = reactive({
  role: route.query.role === 'MERCHANT' ? 'MERCHANT' : 'CUSTOMER',
  account: '',
  password: '',
})

async function handleLogin() {
  if (loading.value) {
    return
  }
  if (!form.account.trim()) {
    return ElMessage.warning('请输入账号')
  }
  if (!form.password) {
    return ElMessage.warning('请输入密码')
  }

  const credentials = { ...form }
  loading.value = true
  try {
    const user = await login(credentials)
    sessionStorage.setItem('loginUser', JSON.stringify(user))
    ElMessage.success('登录成功')
    router.push(credentials.role === 'CUSTOMER' ? '/customer' : '/merchant')
  } catch (error) {
    const message = error.message || '登录失败'
    if (credentials.role === 'MERCHANT' && message.includes('已被拒绝')) {
      await ElMessageBox.alert(message + '\n\n是否前往入驻页重新提交申请？', '入驻申请已被拒绝', {
        confirmButtonText: '重新申请',
        type: 'warning',
      }).catch(() => {})
      router.push({ path: '/merchant/register', query: { phone: credentials.account } })
    } else if (credentials.role === 'MERCHANT' && message.includes('待审核')) {
      ElMessage.warning('您的入驻申请还在审核中，请耐心等待')
    } else {
      ElMessage.error(message)
    }
  } finally {
    loading.value = false
  }
}
</script>

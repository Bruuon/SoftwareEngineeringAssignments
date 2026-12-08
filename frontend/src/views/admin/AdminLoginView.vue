<template>
  <AuthCard eyebrow="PLATFORM ADMIN" title="管理端登录">
    <MomentsLeafTabs
      model-value="ADMIN"
      :options="roles"
      aria-label="登录身份"
      @change="openLogin"
    />
    <el-form :model="form" label-position="top" @submit.prevent="handleLogin">
      <el-form-item label="管理员账号" for="account">
        <el-input
          id="account"
          v-model="form.account"
          name="account"
          autocomplete="username"
          placeholder="管理员账号"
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
    <template #links><RouterLink to="/login">返回普通登录</RouterLink></template>
  </AuthCard>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import MomentsLeafTabs from '@/components/moments/MomentsLeafTabs.vue'
import MomentsPasswordInput from '@/components/moments/MomentsPasswordInput.vue'
import AuthCard from '@/components/ui/AuthCard.vue'

const roles = [
  { label: '顾客', value: 'CUSTOMER' },
  { label: '商家', value: 'MERCHANT' },
  { label: '管理员', value: 'ADMIN' },
]
const router = useRouter()
const loading = ref(false)
const form = reactive({ account: '', password: '' })

function openLogin(role) {
  if (role !== 'ADMIN') {
    router.push({ path: '/login', query: { role } })
  }
}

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

  loading.value = true
  try {
    const user = await login({ role: 'ADMIN', ...form })
    sessionStorage.setItem('loginUser', JSON.stringify(user))
    ElMessage.success('登录成功')
    router.push('/admin')
  } catch (error) {
    ElMessage.error(error.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="page">
    <el-card class="panel">
      <h1>eleme-lite</h1>
      <p class="subtitle">轻量级多商家外卖服务平台</p>

      <el-form :model="form" label-width="0">
        <el-form-item>
          <el-input v-model="form.account" placeholder="手机号 / 账号" />
        </el-form-item>

        <el-form-item>
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码"
            show-password
            @keyup.enter="handleLogin"
          />
        </el-form-item>

        <el-button
          type="primary"
          style="width: 100%"
          :loading="loading"
          @click="handleLogin"
        >
          登录
        </el-button>
      </el-form>

      <div class="links">
        <router-link to="/register">顾客注册</router-link>
        <span class="divider">|</span>
        <router-link to="/merchant/register">商家入驻</router-link>
      </div>
    </el-card>
  </main>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'

const router = useRouter()
const loading = ref(false)
const form = reactive({ account: '', password: '' })

const handleLogin = async () => {
  if (!form.account.trim()) return ElMessage.warning('请输入账号')
  if (!form.password) return ElMessage.warning('请输入密码')

  loading.value = true
  for (const role of ['CUSTOMER', 'MERCHANT']) {
    try {
      const user = await login({ role, ...form })
      sessionStorage.setItem('loginUser', JSON.stringify(user))
      ElMessage.success('登录成功')
      router.push(role === 'CUSTOMER' ? '/customer' : '/merchant')
      loading.value = false
      return
    } catch (e) {
      if (e.message && e.message.includes('不存在')) continue
      ElMessage.error(e.message || '登录失败')
      break
    }
  }
  loading.value = false
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: #f6f7f9;
}
.panel {
  width: 420px;
  max-width: calc(100vw - 32px);
}
h1 {
  margin: 0 0 8px 0;
  text-align: center;
  font-size: 24px;
}
.subtitle {
  text-align: center;
  color: #909399;
  margin-bottom: 24px;
  font-size: 14px;
}
.links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
}
.links a {
  color: #409eff;
  text-decoration: none;
}
.links a:hover {
  text-decoration: underline;
}
.divider {
  margin: 0 8px;
  color: #dcdfe6;
}
</style>
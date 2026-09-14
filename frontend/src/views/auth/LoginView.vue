<template>
  <div class="login-page">
    <div class="banner">
      <div class="banner-overlay"></div>
    </div>

    <div class="form-side">
      <div class="form-inner">
        <div class="logo">
          <span class="logo-icon">🍜</span>
          <span class="logo-text">饿了么</span>
        </div>

        <el-form :model="form" label-width="0" class="login-form">
          <el-form-item>
            <el-radio-group v-model="form.role" class="role-group">
              <el-radio label="CUSTOMER">顾客</el-radio>
              <el-radio label="MERCHANT">商家</el-radio>
            </el-radio-group>
          </el-form-item>

          <el-form-item>
            <el-input
              v-model="form.account"
              placeholder="手机号 / 账号"
              size="large"
            >
              <template #prefix>
                <el-icon><User /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <el-form-item>
            <el-input
              v-model="form.password"
              type="password"
              placeholder="密码"
              size="large"
              show-password
              @keyup.enter="handleLogin"
            >
              <template #prefix>
                <el-icon><Lock /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <el-button
            class="login-btn"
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

        <div class="admin-entry">
          <router-link to="/admin/login">
            <el-icon><Setting /></el-icon>
            管理员登录
          </router-link>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { User, Lock, Setting } from '@element-plus/icons-vue'
import { login } from '@/api/auth'

const router = useRouter()
const loading = ref(false)

const form = reactive({
  role: 'CUSTOMER',
  account: '',
  password: ''
})

const handleLogin = async () => {
  if (!form.account.trim()) return ElMessage.warning('请输入账号')
  if (!form.password) return ElMessage.warning('请输入密码')

  loading.value = true
  try {
    const user = await login(form)
    sessionStorage.setItem('loginUser', JSON.stringify(user))
    ElMessage.success('登录成功')
    router.push(form.role === 'CUSTOMER' ? '/customer' : '/merchant')
  } catch (e) {
    const msg = e.message || '登录失败'

    if (form.role === 'MERCHANT' && msg.includes('已被拒绝')) {
      await ElMessageBox.alert(
        msg + '\n\n是否前往入驻页重新提交申请？',
        '入驻申请已被拒绝',
        {
          confirmButtonText: '重新申请',
          type: 'warning'
        }
      ).catch(() => {})
      router.push({
        path: '/merchant/register',
        query: { phone: form.account }
      })
    } else if (form.role === 'MERCHANT' && msg.includes('待审核')) {
      ElMessage.warning('您的入驻申请还在审核中，请耐心等待')
    } else {
      ElMessage.error(msg)
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  display: flex;
  min-height: 100vh;
  background: #f5f5f5;
}

.banner {
  flex: 6;
  background-image: url('https://images.unsplash.com/photo-1504674900247-0877df9cc836?w=1600');
  background-size: cover;
  background-position: center;
  position: relative;
}
.banner-overlay {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.15);
}

.form-side {
  flex: 4;
  min-width: 480px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
}

.form-inner {
  width: 400px;
}

.logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 48px;
}
.logo-icon {
  font-size: 40px;
}
.logo-text {
  font-size: 26px;
  font-weight: bold;
  color: #2b2f3a;
}

.role-group {
  width: 100%;
  display: flex;
  justify-content: center;
  gap: 32px;
  margin-bottom: 8px;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 22px;
}
.login-form :deep(.el-input__wrapper) {
  border-radius: 8px;
  padding: 6px 14px;
  box-shadow: 0 0 0 1px #e8e8e8 inset;
}
.login-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #ffc200 inset;
}
.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #ffc200 inset;
}

.login-btn {
  width: 100%;
  height: 48px;
  background: #ffc200;
  color: #2b2f3a;
  font-size: 16px;
  font-weight: bold;
  border: none;
  border-radius: 24px;
  margin-top: 8px;
  transition: all 0.2s;
}
.login-btn:hover {
  background: #ffd633;
  transform: translateY(-1px);
}

.links {
  margin-top: 24px;
  text-align: center;
  font-size: 13px;
}
.links a {
  color: #909399;
  text-decoration: none;
}
.links a:hover {
  color: #ffc200;
}
.divider {
  margin: 0 10px;
  color: #dcdfe6;
}

.admin-entry {
  margin-top: 16px;
  text-align: center;
  font-size: 13px;
}
.admin-entry a {
  color: #909399;
  text-decoration: none;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  transition: color 0.2s;
}
.admin-entry a:hover {
  color: #ffc200;
}

@media (max-width: 900px) {
  .banner {
    display: none;
  }
  .form-side {
    flex: 1;
    min-width: auto;
  }
}
</style>
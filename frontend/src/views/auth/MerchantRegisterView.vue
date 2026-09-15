<template>
  <div class="register-page">
    <div class="register-wrapper">
      <div class="register-card">
        <!-- 左侧图 -->
        <div class="banner">
          <div class="banner-overlay"></div>
        </div>

        <!-- 右侧表单 -->
        <div class="form-side">
          <div class="form-inner">
            <div class="logo">
              <span class="logo-icon">🍜</span>
              <span class="logo-text">商家入驻</span>
            </div>

            <el-form :model="form" :rules="rules" ref="formRef" label-width="0" class="register-form">
              <el-form-item prop="phone">
                <el-input v-model="form.phone" placeholder="请输入 11 位手机号" size="large">
                  <template #prefix><el-icon><Phone /></el-icon></template>
                </el-input>
              </el-form-item>

              <el-form-item prop="password">
                <el-input
                  v-model="form.password"
                  type="password"
                  placeholder="密码（6-20位）"
                  size="large"
                  show-password
                >
                  <template #prefix><el-icon><Lock /></el-icon></template>
                </el-input>
              </el-form-item>

              <el-form-item prop="merchantName">
                <el-input v-model="form.merchantName" placeholder="请输入商家名称" size="large">
                  <template #prefix><el-icon><Shop /></el-icon></template>
                </el-input>
              </el-form-item>

              <el-form-item prop="contactName">
                <el-input v-model="form.contactName" placeholder="请输入联系人姓名" size="large">
                  <template #prefix><el-icon><User /></el-icon></template>
                </el-input>
              </el-form-item>

              <el-button class="submit-btn" :loading="loading" @click="handleSubmit">
                提交入驻申请
              </el-button>
            </el-form>

            <div class="links">
              <router-link to="/login">已有账号？去登录</router-link>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Phone, Shop } from '@element-plus/icons-vue'
import request from '@/utils/request'

const router = useRouter()
const loading = ref(false)
const formRef = ref(null)

const form = reactive({
  phone: '',
  password: '',
  merchantName: '',
  contactName: ''
})

const rules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (!value) return callback()
        const ok = /^1[3-9]\d{9}$/.test(value.trim())
        ok ? callback() : callback(new Error('请输入 11 位手机号'))
      },
      trigger: 'blur'
    }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度必须在 6-20 位之间', trigger: 'blur' }
  ],
  merchantName: [
    { required: true, message: '请输入商家名称', trigger: 'blur' }
  ],
  contactName: [
    { required: true, message: '请输入联系人姓名', trigger: 'blur' }
  ]
}

const handleSubmit = async () => {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  loading.value = true
  try {
    await request.post('/merchants', form)
    ElMessage.success('注册成功，等待管理员审核')
    router.push('/login')
  } catch (e) {
    ElMessage.error(e.message || '注册失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* 整页白底 */
.register-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: #fff;
  padding: 24px;
}

/* 中间一块浅灰色区域，卡片放在这里面 */
.register-wrapper {
  width: 960px;
  max-width: 100%;
  padding: 60px 40px;
  background: #f0f2f5;
  border-radius: 16px;
  display: flex;
  justify-content: center;
  align-items: center;
}

/* 卡片 */
.register-card {
  display: flex;
  width: 860px;
  max-width: 100%;
  height: 520px;
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.08);
}

/* 左图 */
.banner {
  flex: 1;
  background-image: url('https://images.unsplash.com/photo-1504674900247-0877df9cc836?w=800');
  background-size: cover;
  background-position: center;
  position: relative;
}
.banner-overlay {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.08);
}

/* 右侧表单 */
.form-side {
  width: 420px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.form-inner {
  width: 320px;
}

.logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 28px;
}
.logo-icon { font-size: 36px; }
.logo-text { font-size: 24px; font-weight: bold; color: #2b2f3a; }

.register-form :deep(.el-form-item) {
  margin-bottom: 16px;
}
.register-form :deep(.el-input__wrapper) {
  border-radius: 8px;
  padding: 6px 14px;
  box-shadow: 0 0 0 1px #e8e8e8 inset;
}
.register-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #ffc200 inset;
}
.register-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #ffc200 inset;
}

.submit-btn {
  width: 100%;
  height: 42px;
  background: #ffc200;
  color: #2b2f3a;
  font-size: 15px;
  font-weight: bold;
  border: none;
  border-radius: 21px;
  margin-top: 8px;
  transition: all 0.2s;
}
.submit-btn:hover {
  background: #ffd633;
  transform: translateY(-1px);
}

.links {
  margin-top: 18px;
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

/* 小屏 */
@media (max-width: 900px) {
  .banner { display: none; }
  .register-wrapper { padding: 24px; }
  .register-card { width: 420px; height: auto; padding: 30px 0; }
  .form-side { width: 100%; }
}
</style>
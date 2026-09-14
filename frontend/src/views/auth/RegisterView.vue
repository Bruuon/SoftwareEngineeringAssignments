<template>
  <main class="page">
    <el-card class="panel">
      <h1>顾客注册</h1>

      <el-form :model="form" label-width="80px">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>

        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="6-20位"
            show-password
          />
        </el-form-item>

        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="请输入昵称" />
        </el-form-item>

      
      </el-form>

      <div class="actions">
        <el-button @click="$router.back()">返回</el-button>
        <el-button type="primary" :loading="loading" @click="handleSubmit">
          注册
        </el-button>
      </div>
    </el-card>
  </main>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/user'

const router = useRouter()
const loading = ref(false)

const form = reactive({
  phone: '',
  password: '',
  nickname: '',
  gender: 0
})

const handleSubmit = async () => {
  if (!form.phone.trim()) return ElMessage.warning('请输入手机号')
  if (!form.password || form.password.length < 6) return ElMessage.warning('密码至少6位')
  if (!form.nickname.trim()) return ElMessage.warning('请输入昵称')

  loading.value = true
  try {
    await register(form)
    ElMessage.success('注册成功，请登录')
    router.push('/login')
  } catch (e) {
    ElMessage.error(e.message || '注册失败')
  } finally {
    loading.value = false
  }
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
  width: 480px;
  max-width: calc(100vw - 32px);
}
h1 {
  text-align: center;
  margin: 0 0 24px 0;
  font-size: 22px;
}
.actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 16px;
}
</style>
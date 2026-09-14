<template>
  <div>
    <div class="toolbar">
      <span class="title">商家审核</span>
    </div>

    <el-table :data="merchants" style="margin-top: 16px;" border v-loading="loading">
      <el-table-column prop="id" label="ID" width="100" />
      <el-table-column prop="merchantName" label="商家名称" />
      <el-table-column prop="phone" label="手机号" width="150" />
      <el-table-column prop="contactName" label="联系人" width="120" />
      <el-table-column label="审核状态" width="120">
        <template #default="{ row }">
          <el-tag :type="auditTagType(row.auditStatus)">{{ auditText(row.auditStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <el-button link type="success" v-if="row.auditStatus === 0" @click="handleAudit(row, 1)">通过</el-button>
          <el-button link type="danger" v-if="row.auditStatus === 0" @click="handleAudit(row, 2)">拒绝</el-button>
          <span v-else style="color:#909399;font-size:13px">已审核</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const merchants = ref([])
const loading = ref(false)

const auditText = (s) => ['待审核', '已通过', '已拒绝'][s] ?? '未知'
const auditTagType = (s) => ['warning', 'success', 'danger'][s] ?? 'info'

const loadMerchants = async () => {
  loading.value = true
  try {
    // 假设后端有 GET /admin/merchants 返回全部商家，没有的话要补
    merchants.value = await request.get('/admin/merchants')
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const handleAudit = async (row, status) => {
  const action = status === 1 ? '通过' : '拒绝'
  await ElMessageBox.confirm(`确定${action}「${row.merchantName}」？`, '提示')
  await request.post(`/admin/merchants/${row.id}`, { status, reason: '' })
  ElMessage.success('审核成功')
  loadMerchants()
}

onMounted(loadMerchants)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fff;
  padding: 16px;
  border-radius: 8px;
}
.title {
  font-size: 16px;
  font-weight: bold;
}
</style>
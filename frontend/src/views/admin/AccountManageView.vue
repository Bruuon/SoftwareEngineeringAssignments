<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>账号治理</h1>
      </div>
      <span class="hint">共 {{ merchants.length }} 个商家</span>
    </header>

    <WorkspaceTable :data="merchants" v-loading="loading">
      <el-table-column prop="id" label="编号" width="100" />
      <el-table-column prop="merchantName" label="商家名称" min-width="160" />
      <el-table-column prop="phone" label="手机号" width="150" />
      <el-table-column prop="contactName" label="联系人" width="120" />
      <el-table-column label="审核状态" width="110">
        <template #default="{ row }">
          <el-tag :type="auditTagType(row.auditStatus)">{{ auditText(row.auditStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="账号状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.accountStatus === 1 ? 'success' : 'danger'">
            {{ row.accountStatus === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button
            link
            type="danger"
            v-if="row.auditStatus === 1 && row.accountStatus === 1"
            @click="handleDisable(row)"
            >停用</el-button
          >
          <el-button
            link
            type="success"
            v-if="row.auditStatus === 1 && row.accountStatus === 0"
            @click="handleEnable(row)"
            >启用</el-button
          >
          <span v-if="row.auditStatus !== 1" class="hint">未通过审核</span>
        </template>
      </el-table-column>
    </WorkspaceTable>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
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
    merchants.value = await request.get('/admin/merchants')
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const handleDisable = async (row) => {
  await ElMessageBox.confirm(
    `确定停用「${row.merchantName}」的账号？停用后该商家无法登录`,
    '提示',
    {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
      customClass: 'center-message-box',
      width: '500px',
    },
  )
  await request.post(`/admin/merchants/${row.id}/disable`)
  ElMessage.success('已停用')
  loadMerchants()
}

const handleEnable = async (row) => {
  await ElMessageBox.confirm(`确定启用「${row.merchantName}」的账号？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
    customClass: 'center-message-box',
    width: '500px',
  })
  await request.post(`/admin/merchants/${row.id}/enable`)
  ElMessage.success('已启用')
  loadMerchants()
}

onMounted(loadMerchants)
</script>

<style src="../../assets/workspace-pages.css"></style>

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
      <el-table-column prop="rejectReason" label="拒绝原因" width="180">
        <template #default="{ row }">
          <span style="color:#909399;font-size:13px">{{ row.rejectReason || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" v-if="row.auditStatus === 0" @click="handleAudit(row, 1)">通过</el-button>
          <el-button link type="danger" v-if="row.auditStatus === 0" @click="openRejectDialog(row)">拒绝</el-button>
          <span v-else style="color:#909399;font-size:13px">已审核</span>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="rejectDialogVisible"
      title="拒绝原因"
      width="500px"
      align-center
    >
      <el-form label-width="80px">
        <el-form-item label="商家">
          <span>{{ currentRow?.merchantName }}</span>
        </el-form-item>
        <el-form-item label="拒绝原因">
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="3"
            placeholder="请填写拒绝原因（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectDialogVisible = false">取消</el-button>
        <el-button type="danger" @click="confirmReject">确认拒绝</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const merchants = ref([])
const loading = ref(false)
const rejectDialogVisible = ref(false)
const rejectReason = ref('')
const currentRow = ref(null)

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

const handleAudit = async (row, status) => {
  await ElMessageBox.confirm(
    `确定通过「${row.merchantName}」的入驻申请？`,
    '提示',
    {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
      customClass: 'center-message-box',
      width: '500px'
    }
  )
  try {
    await request.post(`/admin/merchants/${row.id}/review`, { status, reason: '' })
    ElMessage.success('审核通过')
    loadMerchants()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const openRejectDialog = (row) => {
  currentRow.value = row
  rejectReason.value = ''
  rejectDialogVisible.value = true
}

const confirmReject = async () => {
  try {
    await request.post(`/admin/merchants/${currentRow.value.id}/review`, {
      status: 2,
      reason: rejectReason.value.trim()
    })
    ElMessage.success('已拒绝')
    rejectDialogVisible.value = false
    loadMerchants()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

onMounted(loadMerchants)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fff;
  padding: 16px 18px;
  border: 1px solid var(--app-border);
  border-radius: var(--app-radius);
  box-shadow: var(--app-shadow);
}
.title {
  font-size: 16px;
  font-weight: bold;
  color: var(--app-text);
}
</style>

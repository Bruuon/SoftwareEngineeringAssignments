<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>店铺审核</h1>
      </div>
    </header>
    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <!-- Tab 1：店铺创建审核 -->
      <el-tab-pane label="店铺创建审核" name="create">
        <WorkspaceTable :data="shops" v-loading="loading">
          <el-table-column prop="id" label="编号" width="100" />
          <el-table-column prop="shopName" label="店铺名称" min-width="160" />
          <el-table-column prop="address" label="地址" min-width="170" />
          <el-table-column label="地图位置" min-width="180">
            <template #default="{ row }">
              {{ locationText(row.longitude, row.latitude) }}
            </template>
          </el-table-column>
          <el-table-column prop="phone" label="联系电话" width="160" />
          <el-table-column label="审核状态" width="120">
            <template #default="{ row }">
              <el-tag :type="auditTagType(row.auditStatus)">{{
                auditText(row.auditStatus)
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="success"
                v-if="row.auditStatus === 0"
                @click="handleAudit(row, 1)"
                >通过</el-button
              >
              <el-button
                link
                type="danger"
                v-if="row.auditStatus === 0"
                @click="handleAudit(row, 2)"
                >拒绝</el-button
              >
              <span v-else class="hint">已审核</span>
            </template>
          </el-table-column>
        </WorkspaceTable>
      </el-tab-pane>

      <!-- Tab 2：店铺修改审核 -->
      <el-tab-pane label="店铺修改审核" name="modify">
        <WorkspaceTable :data="shopAudits" v-loading="shopAuditLoading">
          <el-table-column prop="id" label="编号" width="80" />
          <el-table-column prop="shopName" label="店铺名称" min-width="160" />
          <el-table-column label="修改内容" min-width="320">
            <template #default="{ row }">
              <div v-if="row.newShopName && row.newShopName !== row.shopName" class="diff-row">
                名称：<span class="old">{{ row.shopName }}</span>
                <span class="arrow">→</span>
                <span class="new">{{ row.newShopName }}</span>
              </div>
              <div v-if="row.newAddress && row.newAddress !== row.oldAddress" class="diff-row">
                地址：<span class="old">{{ row.oldAddress }}</span>
                <span class="arrow">→</span>
                <span class="new">{{ row.newAddress }}</span>
              </div>
              <div v-if="row.newLongitude != null && row.newLatitude != null" class="diff-row">
                地图位置：
                <template v-if="row.status === 0">
                  <span class="old">{{ locationText(row.oldLongitude, row.oldLatitude) }}</span>
                  <span class="arrow">→</span>
                </template>
                <span class="new">{{ locationText(row.newLongitude, row.newLatitude) }}</span>
              </div>
              <div v-if="row.newPhone && row.newPhone !== row.oldPhone" class="diff-row">
                电话：<span class="old">{{ row.oldPhone }}</span>
                <span class="arrow">→</span>
                <span class="new">{{ row.newPhone }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="auditTagType(row.status)">{{ auditText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="拒绝原因" width="160">
            <template #default="{ row }">
              <span class="hint">{{ row.reason || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="success"
                v-if="row.status === 0"
                @click="handleShopAudit(row, 1)"
                >通过</el-button
              >
              <el-button
                link
                type="danger"
                v-if="row.status === 0"
                @click="openShopRejectDialog(row)"
                >拒绝</el-button
              >
              <span v-else class="hint">已审核</span>
            </template>
          </el-table-column>
        </WorkspaceTable>

        <el-pagination
          class="application-pages"
          layout="total, prev, pager, next"
          :total="shopAuditTotal"
          :page-size="shopAuditPageSize"
          :current-page="shopAuditPage"
          @current-change="handleShopAuditPageChange"
        />
      </el-tab-pane>
    </el-tabs>

    <!-- 店铺修改审核拒绝弹窗 -->
    <el-dialog v-model="shopRejectDialogVisible" title="拒绝原因" width="500px" align-center>
      <el-form label-width="80px">
        <el-form-item label="店铺">
          <span>{{ currentShopRow?.shopName }}</span>
        </el-form-item>
        <el-form-item label="拒绝原因">
          <el-input
            v-model="shopRejectReason"
            type="textarea"
            :rows="3"
            placeholder="请填写拒绝原因（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shopRejectDialogVisible = false">取消</el-button>
        <el-button type="danger" @click="confirmShopReject">确认拒绝</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const activeTab = ref('create')

// 店铺创建审核
const shops = ref([])
const loading = ref(false)

// 店铺修改审核
const shopAudits = ref([])
const shopAuditLoading = ref(false)
const shopAuditPage = ref(1)
const shopAuditPageSize = ref(10)
const shopAuditTotal = ref(0)
const shopRejectDialogVisible = ref(false)
const shopRejectReason = ref('')
const currentShopRow = ref(null)

const auditText = (s) => ['待审核', '已通过', '已拒绝'][s] ?? '未知'
const locationText = (longitude, latitude) =>
  longitude == null || latitude == null
    ? '未标注'
    : `${Number(longitude).toFixed(6)}, ${Number(latitude).toFixed(6)}`
const auditTagType = (s) => ['warning', 'success', 'danger'][s] ?? 'info'

// ==================== 店铺创建审核 ====================

const loadShops = async () => {
  loading.value = true
  try {
    shops.value = await request.get('/admin/shops')
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const handleAudit = async (row, status) => {
  const action = status === 1 ? '通过' : '拒绝'
  await ElMessageBox.confirm(`确定${action}「${row.shopName}」？`, '提示')
  await request.post(`/admin/shops/${row.id}/review`, { status, reason: '' })
  ElMessage.success('审核成功')
  loadShops()
}

// ==================== 店铺修改审核 ====================

const loadShopAudits = async () => {
  shopAuditLoading.value = true
  try {
    const res = await request.get('/admin/shop-audits', {
      params: { status: 0, page: shopAuditPage.value, pageSize: shopAuditPageSize.value },
    })
    shopAudits.value = res.records || []
    shopAuditTotal.value = res.total || 0
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    shopAuditLoading.value = false
  }
}

const handleShopAuditPageChange = (page) => {
  shopAuditPage.value = page
  loadShopAudits()
}

const handleShopAudit = async (row, status) => {
  await ElMessageBox.confirm(`确定通过「${row.shopName}」的修改申请？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  })
  try {
    await request.post(`/admin/shop-audits/${row.id}`, { status, reason: '' })
    ElMessage.success('审核通过')
    loadShopAudits()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const openShopRejectDialog = (row) => {
  currentShopRow.value = row
  shopRejectReason.value = ''
  shopRejectDialogVisible.value = true
}

const confirmShopReject = async () => {
  try {
    await request.post(`/admin/shop-audits/${currentShopRow.value.id}`, {
      status: 2,
      reason: shopRejectReason.value.trim(),
    })
    ElMessage.success('已拒绝')
    shopRejectDialogVisible.value = false
    loadShopAudits()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

// ==================== Tab 切换 ====================

const onTabChange = (name) => {
  if (name === 'modify') {
    loadShopAudits()
  }
}

onMounted(() => {
  loadShops()
})
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.diff-row {
  font-size: 13px;
  line-height: 22px;
}
.old {
  color: var(--ink-muted);
  text-decoration: line-through;
}
.arrow {
  color: var(--ink-muted);
  margin: 0 6px;
}
.new {
  color: var(--status-sage);
  font-weight: 500;
}

.application-pages {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>

<template>
  <div>
    <div class="toolbar">
      <div class="left">
        <el-select v-model="shopId" placeholder="请选择店铺" style="width: 220px;" @change="loadOrders">
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="请输入订单号"
          style="width: 220px; margin-left: 12px;"
          clearable
          @keyup.enter="loadOrders"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-select v-model="statusFilter" placeholder="全部状态" style="width: 140px; margin-left: 12px;" @change="loadOrders">
          <el-option label="全部状态" :value="null" />
          <el-option label="待付款" :value="1" />
          <el-option label="待派送" :value="2" />
          <el-option label="已派送" :value="3" />
          <el-option label="已完成" :value="4" />
          <el-option label="已取消" :value="5" />
        </el-select>
      </div>
    </div>

    <el-table :data="orders" style="margin-top: 16px;" border v-loading="loading">
      <el-table-column prop="orderNo" label="订单号" width="200" />
      <el-table-column prop="consignee" label="顾客" width="120" />
      <el-table-column label="金额" width="120">
        <template #default="{ row }">¥{{ row.amount?.toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="下单时间" width="180" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button link type="primary" v-if="row.status === 2" @click="handleDispatch(row)">派送</el-button>
          <el-button link type="success" v-if="row.status === 3" @click="handleComplete(row)">完成</el-button>
          <span v-if="row.status !== 2 && row.status !== 3" style="color:#909399;font-size:13px">不可操作</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { getMerchantShopList } from '@/api/shop'

const shops = ref([])
const shopId = ref(null)
const keyword = ref('')
const statusFilter = ref(null)
const orders = ref([])
const loading = ref(false)

const loadShops = async () => {
  try {
    shops.value = await getMerchantShopList()
    if (shops.value.length > 0) {
      shopId.value = shops.value[0].id
      loadOrders()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  }
}

const loadOrders = async () => {
  if (!shopId.value) return
  loading.value = true
  try {
    const result = await request.get(`/merchant/shops/${shopId.value}/orders`, {
      params: {
        status: statusFilter.value,
        page: 1,
        pageSize: 20
      }
    })
    orders.value = result.records || []
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const statusText = (s) => ['', '待付款', '待派送', '已派送', '已完成', '已取消'][s] ?? '未知'
const statusTagType = (s) => ['', 'warning', 'primary', 'info', 'success', 'danger'][s] ?? 'info'

const handleDispatch = async (row) => {
  await request.post(`/merchant/orders/${row.id}/dispatch`)
  ElMessage.success('已派送')
  loadOrders()
}

const handleComplete = async (row) => {
  await request.post(`/merchant/orders/${row.id}/complete`)
  ElMessage.success('已完成')
  loadOrders()
}

onMounted(loadShops)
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
.left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0;
}
.search-input {
  width: 240px;
}
.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
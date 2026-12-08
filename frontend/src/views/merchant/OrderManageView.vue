<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>订单明细</h1>
      </div>
    </header>
    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="shopId"
          placeholder="请选择店铺"
          class="shop-select"
          @change="loadOrders"
        >
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="请输入订单号"
          class="search-input"
          clearable
          @keyup.enter="loadOrders"
        >
          <template #prefix>
            <AppIcon name="search" :size="16" />
          </template>
        </el-input>
        <el-select
          v-model="statusFilter"
          placeholder="全部状态"
          class="type-select"
          @change="loadOrders"
        >
          <el-option label="全部状态" :value="null" />
          <el-option label="待付款" :value="1" />
          <el-option label="待派送" :value="2" />
          <el-option label="已派送" :value="3" />
          <el-option label="已完成" :value="4" />
          <el-option label="已取消" :value="5" />
        </el-select>
      </div>
    </div>

    <WorkspaceTable :data="orders" v-loading="loading">
      <el-table-column prop="orderNo" label="订单号" min-width="240">
        <template #default="{ row }">
          <div class="order-reference">
            <span>{{ row.orderNo }}</span>
            <MomentsCopyButton v-if="row.orderNo" :text="row.orderNo" />
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="consignee" label="顾客" width="120" />
      <el-table-column label="金额" width="120">
        <template #default="{ row }">¥{{ row.amount?.toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="getOrderStatusTagType(row.status)">{{
            getOrderStatusText(row.status)
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="下单时间" width="180" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button link type="primary" v-if="row.status === 2" @click="handleDispatch(row)"
            >派送</el-button
          >
          <el-button link type="success" v-if="row.status === 3" @click="handleComplete(row)"
            >完成</el-button
          >
          <span v-if="row.status !== 2 && row.status !== 3" class="hint">不可操作</span>
        </template>
      </el-table-column>
    </WorkspaceTable>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import MomentsCopyButton from '@/components/moments/MomentsCopyButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { getMerchantShopList } from '@/api/shop'
import { getOrderStatusTagType, getOrderStatusText } from '@/utils/orderStatus'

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
  if (!shopId.value) {
    return
  }
  loading.value = true
  try {
    const result = await request.get(`/merchant/shops/${shopId.value}/orders`, {
      params: {
        status: statusFilter.value,
        page: 1,
        pageSize: 20,
      },
    })
    orders.value = result.records || []
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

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

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.order-reference {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-wrap: anywhere;
}
</style>

<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>店铺红包</h1>
      </div>
    </header>
    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="shopId"
          placeholder="请选择店铺"
          class="shop-select"
          @change="loadTemplates"
        >
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <span class="hint">店铺红包限本店领取和使用</span>
      </div>
      <div class="actions">
        <el-button type="primary" :disabled="!shopId" @click="openDialog">
          <AppIcon name="plus" :size="16" />新建店铺红包
        </el-button>
      </div>
    </div>

    <div v-if="!loadingShops && shops.length === 0" class="empty">请先创建店铺</div>

    <WorkspaceTable v-else :data="templates" v-loading="loading">
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column label="类型" width="110">
        <template #default="{ row }">{{ typeText(row.type) }}</template>
      </el-table-column>
      <el-table-column label="面额 / 门槛（元）" width="160">
        <template #default="{ row }">
          <span v-if="row.type === 3"
            >{{ row.discountRate }} 折，封顶 {{ fenToYuan(row.maxDiscount) }}</span
          >
          <span v-else>{{ fenToYuan(row.faceValue) }} / {{ fenToYuan(row.threshold) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="库存" width="110">
        <template #default="{ row }">{{ row.remainingStock }} / {{ row.totalStock }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <div class="row-actions">
            <MomentsInkSwitch
              v-if="[0, 1, 2].includes(row.status)"
              as-button
              :model-value="row.status === 1"
              :aria-label="row.name + '上线状态'"
              @change="changeStatus(row, $event ? 1 : 2)"
            >
              {{ row.status === 1 ? '暂停' : '上线' }}
            </MomentsInkSwitch>
            <el-button v-if="row.status !== 3" link type="danger" @click="changeStatus(row, 3)">
              结束
            </el-button>
          </div>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog v-model="dialogVisible" title="新建店铺红包" width="520px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="如：本店满 30 减 5" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.type">
            <el-option label="无门槛券" :value="1" />
            <el-option label="满减券" :value="2" />
            <el-option label="折扣券" :value="3" />
            <el-option label="免配送费券" :value="5" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.type !== 3 && form.type !== 5" label="面额">
          <el-input-number v-model="form.faceValue" :min="0" :precision="2" />
        </el-form-item>
        <el-form-item v-if="form.type === 3" label="折扣（如 85 折）">
          <el-input-number v-model="form.discountRate" :min="1" :max="99" />
        </el-form-item>
        <el-form-item v-if="form.type === 3" label="最多优惠">
          <el-input-number v-model="form.maxDiscount" :min="0" :precision="2" />
        </el-form-item>
        <el-form-item v-if="form.type !== 1" label="门槛">
          <el-input-number v-model="form.threshold" :min="0" :precision="2" />
        </el-form-item>
        <el-form-item label="总库存">
          <el-input-number v-model="form.totalStock" :min="1" />
        </el-form-item>
        <el-form-item label="每人限领">
          <el-input-number v-model="form.perUserLimit" :min="1" />
        </el-form-item>
        <el-form-item label="领取后有效小时">
          <el-input-number v-model="form.validHours" :min="1" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import MomentsInkSwitch from '@/components/moments/MomentsInkSwitch.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getMerchantShopList } from '@/api/shop'
import { changeTemplateStatus, createCouponTemplate, getCouponTemplates } from '@/api/coupon'
import { fenToYuan } from '@/utils/coupon'

const shops = ref([])
const shopId = ref(null)
const templates = ref([])
const loadingShops = ref(true)
const loading = ref(false)
const dialogVisible = ref(false)

// 商家不配品类券、不配膨胀券，那是平台运营的玩法
const emptyForm = () => ({
  name: '',
  type: 2,
  faceValue: 0,
  threshold: 0,
  discountRate: 90,
  maxDiscount: 0,
  totalStock: 100,
  perUserLimit: 1,
  validMode: 2,
  validHours: 72,
})
const form = reactive(emptyForm())

const typeText = (type) =>
  ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 5: '免配送费券' })[type] || '未知'
const statusText = (s) => ['草稿', '生效中', '已暂停', '已结束'][s] ?? '未知'
const statusTagType = (s) => ['info', 'success', 'warning', 'danger'][s] ?? 'info'

const loadShops = async () => {
  loadingShops.value = true
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred = shops.value.find((s) => s.businessStatus === 1) || shops.value[0]
      shopId.value = preferred.id
      await loadTemplates()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  } finally {
    loadingShops.value = false
  }
}

const loadTemplates = async () => {
  if (!shopId.value) {
    return
  }
  loading.value = true
  try {
    templates.value = (await getCouponTemplates(null, shopId.value)) || []
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const openDialog = () => {
  Object.assign(form, emptyForm())
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (!form.name.trim()) {
    return ElMessage.warning('请输入名称')
  }
  const payload = { ...form, shopId: shopId.value, inflatable: false }
  if (form.type === 3 || form.type === 5) {
    payload.faceValue = 0
  }
  if (form.type === 1) {
    payload.threshold = 0
  }
  if (form.type !== 3) {
    delete payload.discountRate
    delete payload.maxDiscount
  }
  try {
    await createCouponTemplate(payload)
    ElMessage.success('已创建为草稿，上线后顾客在店铺页可领')
    dialogVisible.value = false
    await loadTemplates()
  } catch (e) {
    ElMessage.error(e.message || '创建失败')
  }
}

const changeStatus = async (row, status) => {
  if (status === 3) {
    await ElMessageBox.confirm('结束后不可恢复，已发出的券不受影响，确定？', '提示')
  }
  try {
    await changeTemplateStatus(row.id, status)
    ElMessage.success(['', '已上线', '已暂停', '已结束'][status])
    await loadTemplates()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

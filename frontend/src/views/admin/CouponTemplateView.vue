<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>红包模板</h1>
        <p class="heading-count">共 {{ templates.length }} 个模板</p>
      </div>
      <div class="actions">
        <span v-if="recallResult !== null" class="hint"
          >本次召回 {{ recallResult }} 张过期新人券</span
        >
        <el-button @click="handleRecall">召回过期新人券</el-button>
        <el-button type="primary" @click="openDialog">
          <AppIcon name="plus" :size="16" />新建模板
        </el-button>
      </div>
    </header>

    <WorkspaceTable :data="templates" v-loading="loading">
      <el-table-column prop="id" label="编号" width="80" />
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

    <el-dialog v-model="dialogVisible" title="新建红包模板" width="560px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="名称">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.type">
            <el-option label="无门槛券" :value="1" />
            <el-option label="满减券" :value="2" />
            <el-option label="折扣券" :value="3" />
            <el-option label="品类券" :value="4" />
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
        <el-form-item v-if="form.type === 4" label="品类 ID">
          <el-input-number v-model="form.categoryId" :min="1" />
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
        <el-form-item label="可膨胀">
          <MomentsInkSwitch v-model="form.inflatable" aria-label="允许膨胀" />
        </el-form-item>
        <template v-if="form.inflatable">
          <el-form-item label="膨胀上限">
            <el-input-number v-model="form.inflateMax" :min="0" :precision="2" />
          </el-form-item>
          <el-form-item label="每次最少加">
            <el-input-number v-model="form.inflateMinStep" :min="0" :precision="2" />
          </el-form-item>
          <el-form-item label="每次最多加">
            <el-input-number v-model="form.inflateMaxStep" :min="0" :precision="2" />
          </el-form-item>
          <el-form-item label="最多膨胀次数">
            <el-input-number v-model="form.inflateTimes" :min="1" />
          </el-form-item>
          <el-form-item label="膨胀后有效小时">
            <el-input-number v-model="form.inflateValidHours" :min="1" />
          </el-form-item>
        </template>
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
import {
  changeTemplateStatus,
  createCouponTemplate,
  getCouponTemplates,
  triggerCouponRecall,
} from '../../api/coupon'
import { fenToYuan } from '../../utils/coupon'

const templates = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const recallResult = ref(null)

const emptyForm = () => ({
  name: '',
  type: 2,
  faceValue: 0,
  threshold: 0,
  discountRate: 90,
  maxDiscount: 0,
  categoryId: null,
  totalStock: 100,
  perUserLimit: 1,
  validMode: 2,
  validHours: 72,
  inflatable: false,
  inflateMax: 0,
  inflateMinStep: 0,
  inflateMaxStep: 0,
  inflateTimes: 3,
  inflateValidHours: 24,
})
const form = reactive(emptyForm())

const typeText = (type) =>
  ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' })[type] || '未知'
const statusText = (s) => ['草稿', '生效中', '已暂停', '已结束'][s] ?? '未知'
const statusTagType = (s) => ['info', 'success', 'warning', 'danger'][s] ?? 'info'

const loadTemplates = async () => {
  loading.value = true
  try {
    templates.value = (await getCouponTemplates()) || []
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
    return ElMessage.warning('请输入模板名称')
  }
  const payload = { ...form }
  if (form.type === 3 || form.type === 5) {
    payload.faceValue = 0
  }
  // 无门槛券的门槛恒为 0，切换类型前填过的值不带出去
  if (form.type === 1) {
    payload.threshold = 0
  }
  if (form.type !== 3) {
    delete payload.discountRate
    delete payload.maxDiscount
  }
  if (form.type !== 4) {
    delete payload.categoryId
  }
  if (!form.inflatable) {
    delete payload.inflateMax
    delete payload.inflateMinStep
    delete payload.inflateMaxStep
    delete payload.inflateTimes
    delete payload.inflateValidHours
  }
  try {
    await createCouponTemplate(payload)
    ElMessage.success('已创建为草稿，上线后顾客可领')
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

const handleRecall = async () => {
  try {
    const result = await triggerCouponRecall()
    recallResult.value = result?.recalled ?? 0
  } catch (e) {
    ElMessage.error(e.message || '召回失败')
  }
}

onMounted(loadTemplates)
</script>

<style src="../../assets/workspace-pages.css"></style>

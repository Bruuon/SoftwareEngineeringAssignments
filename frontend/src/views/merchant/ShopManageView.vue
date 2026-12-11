<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>店铺管理</h1>
        <p class="heading-count">共 {{ shops.length }} 家店铺</p>
      </div>
      <div class="actions">
        <el-button type="primary" @click="openDialog()">
          <AppIcon name="plus" :size="16" />创建店铺
        </el-button>
      </div>
    </header>

    <WorkspaceTable :data="shops" v-loading="loading">
      <el-table-column prop="shopName" label="店铺名称" min-width="160" />
      <el-table-column prop="address" label="地址" min-width="170" />
      <el-table-column prop="phone" label="联系电话" width="160" />
      <el-table-column label="审核状态" width="100">
        <template #default="{ row }">
          <el-tag :type="auditTagType(row.auditStatus)">{{ auditText(row.auditStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="经营状态" width="100">
        <template #default="{ row }">
          <el-tag :type="businessTagType(row.businessStatus)">{{
            businessText(row.businessStatus)
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <div class="row-actions">
            <el-button link type="primary" @click="openDialog(row)">修改</el-button>
            <template v-if="row.auditStatus === 1">
              <MomentsInkSwitch
                v-if="row.businessStatus === 1 || row.businessStatus === 2"
                as-button
                :model-value="row.businessStatus === 1"
                :aria-label="row.shopName + '营业状态'"
                @change="$event ? handleOpen(row) : handleClose(row)"
              >
                {{ row.businessStatus === 1 ? '临时闭店' : '恢复营业' }}
              </MomentsInkSwitch>
              <template v-else-if="row.businessStatus === 0">
                <el-button link type="success" @click="handleOpen(row)">开始营业</el-button>
                <el-button link type="warning" @click="handleClose(row)">临时闭店</el-button>
              </template>
            </template>
            <span v-else class="hint">
              {{ row.auditStatus === 0 ? '待审核，暂不可营业' : '审核未通过' }}
            </span>
          </div>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog
      v-model="dialogVisible"
      :title="editId ? '修改店铺' : '创建店铺'"
      width="min(680px, calc(100vw - 24px))"
    >
      <el-form :model="form" :rules="rules" ref="formRef" label-width="80px" @submit.prevent>
        <el-form-item label="店铺名称" prop="shopName">
          <el-input v-model="form.shopName" />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="form.address" />
        </el-form-item>
        <el-form-item label="地图位置" :required="requiresLocation" :error="locationError">
          <ShopLocationPicker
            v-if="dialogVisible"
            :longitude="form.longitude"
            :latitude="form.latitude"
            @select="confirmLocation"
          />
          <span v-if="requiresLocation && !hasConfirmedLocation" class="hint">
            请在地图上确认与经营地址对应的位置
          </span>
          <span v-else-if="hasConfirmedLocation" class="hint">已确认店铺位置</span>
        </el-form-item>
        <el-form-item label="联系电话" prop="phone">
          <el-input v-model="form.phone" placeholder="请输入 11 位手机号" />
        </el-form-item>
        <el-form-item label="起送价">
          <el-input-number v-model="form.minOrderAmount" :min="0" :precision="2" :step="1" />
        </el-form-item>
        <el-form-item label="配送费">
          <el-input-number v-model="form.deliveryFee" :min="0" :precision="2" :step="1" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import MomentsInkSwitch from '@/components/moments/MomentsInkSwitch.vue'
import ShopLocationPicker from '@/components/ShopLocationPicker.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import { computed, ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getMerchantShopList, createShop, updateShop, closeShop, openShop } from '@/api/shop'

const shops = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editedShop = ref(null)
const editId = computed(() => editedShop.value?.id)
const formRef = ref(null)
const submitting = ref(false)
const locationError = ref('')
const confirmedAddress = ref(null)
const form = reactive({
  shopName: '',
  address: '',
  longitude: null,
  latitude: null,
  phone: '',
  minOrderAmount: 0,
  deliveryFee: 0,
})
const addressChanged = computed(() => editId.value && form.address.trim() !== editedShop.value.address)
const requiresLocation = computed(() => !editId.value || addressChanged.value)
const hasConfirmedLocation = computed(() =>
  form.longitude != null && form.latitude != null && confirmedAddress.value === form.address.trim(),
)

const rules = {
  shopName: [{ required: true, whitespace: true, message: '请输入店铺名称', trigger: 'blur' }],
  address: [{ required: true, whitespace: true, message: '请输入地址', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入联系电话', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (!value) {
          return callback()
        }
        const ok = /^1[3-9]\d{9}$/.test(value.trim())
        ok ? callback() : callback(new Error('请输入 11 位手机号'))
      },
      trigger: 'blur',
    },
  ],
}

const auditText = (s) => ['待审核', '已通过', '已拒绝'][s] ?? '未知'
const auditTagType = (s) => ['warning', 'success', 'danger'][s] ?? 'info'
const businessText = (s) => ['休息中', '营业中', '临时闭店', '已关店'][s] ?? '未知'
const businessTagType = (s) => ['info', 'success', 'warning', 'danger'][s] ?? 'info'

const loadShops = async () => {
  loading.value = true
  try {
    shops.value = await getMerchantShopList()
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

const openDialog = (row) => {
  editedShop.value = row ?? null
  Object.assign(form, {
    shopName: row?.shopName ?? '',
    address: row?.address ?? '',
    longitude: row?.longitude == null ? null : Number(row.longitude),
    latitude: row?.latitude == null ? null : Number(row.latitude),
    phone: row?.phone ?? '',
    minOrderAmount: Number(row?.minOrderAmount ?? 0),
    deliveryFee: Number(row?.deliveryFee ?? 0),
  })
  confirmedAddress.value = form.address.trim()
  locationError.value = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function confirmLocation({ longitude, latitude, address }) {
  if (address) form.address = address
  form.longitude = longitude
  form.latitude = latitude
  confirmedAddress.value = form.address.trim()
  locationError.value = ''
}

const handleSubmit = async () => {
  if (submitting.value) return
  submitting.value = true
  try {
    const valid = await formRef.value.validate().catch(() => false)
    if (!valid) return
    if (requiresLocation.value && !hasConfirmedLocation.value) {
      locationError.value = '请在高德地图上确认店铺位置'
      return
    }

    const { shopName, longitude, latitude, phone, minOrderAmount, deliveryFee } = form
    const address = form.address.trim()
    if (editId.value) {
      const row = editedShop.value
      const nameChanged = shopName.trim() !== row.shopName
      const locationChanged = longitude != null && latitude != null
        && (longitude !== Number(row.longitude ?? NaN) || latitude !== Number(row.latitude ?? NaN))
      const fields = { phone, minOrderAmount, deliveryFee }
      if (nameChanged) fields.shopName = shopName
      if (addressChanged.value || locationChanged) Object.assign(fields, { address, longitude, latitude })
      const needsReview = row.auditStatus === 2 || (row.auditStatus === 1
        && (nameChanged || addressChanged.value || locationChanged))
      await updateShop(editId.value, fields)
      ElMessage.success(needsReview ? '修改申请已提交，等待管理员审核' : '已保存修改')
    } else {
      await createShop({ shopName, address, longitude, latitude, phone })
      ElMessage.success('创建成功，等待审核')
    }
    dialogVisible.value = false
    loadShops()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  } finally {
    submitting.value = false
  }
}

const handleClose = async (row) => {
  await ElMessageBox.confirm('确定临时闭店？', '提示')
  try {
    await closeShop(row.id)
    ElMessage.success('已临时闭店')
    loadShops()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const handleOpen = async (row) => {
  try {
    await openShop(row.id)
    ElMessage.success(row.businessStatus === 0 ? '已开始营业' : '已恢复营业')
    loadShops()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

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
              <el-button
                v-else-if="row.businessStatus === 0"
                link
                type="warning"
                @click="handleClose(row)"
                >临时闭店</el-button
              >
            </template>
            <span v-else class="hint">
              {{ row.auditStatus === 0 ? '待审核，暂不可营业' : '审核未通过' }}
            </span>
          </div>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog v-model="dialogVisible" :title="editId ? '修改店铺' : '创建店铺'" width="500px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="80px">
        <el-form-item label="店铺名称" prop="shopName">
          <el-input v-model="form.shopName" />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="form.address" />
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
        <el-button type="primary" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import MomentsInkSwitch from '@/components/moments/MomentsInkSwitch.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getMerchantShopList, createShop, updateShop, closeShop, openShop } from '@/api/shop'

const shops = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const formRef = ref(null)
const form = reactive({ shopName: '', address: '', phone: '', minOrderAmount: 0, deliveryFee: 0 })

const rules = {
  shopName: [{ required: true, message: '请输入店铺名称', trigger: 'blur' }],
  address: [{ required: true, message: '请输入地址', trigger: 'blur' }],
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
  if (row) {
    editId.value = row.id
    form.shopName = row.shopName
    form.address = row.address
    form.phone = row.phone
    form.minOrderAmount = Number(row.minOrderAmount ?? 0)
    form.deliveryFee = Number(row.deliveryFee ?? 0)
  } else {
    editId.value = null
    form.shopName = ''
    form.address = ''
    form.phone = ''
    form.minOrderAmount = 0
    form.deliveryFee = 0
  }
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

const handleSubmit = async () => {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  try {
    if (editId.value) {
      // 修改店铺信息 —— 提交审核申请，等待管理员审核
      await updateShop(editId.value, { ...form })
      ElMessage.success('修改申请已提交，等待管理员审核')
    } else {
      // 创建接口不收费用字段，审核通过后再在"修改"里设置
      await createShop({ shopName: form.shopName, address: form.address, phone: form.phone })
      ElMessage.success('创建成功，等待审核')
    }
    dialogVisible.value = false
    loadShops()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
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
    ElMessage.success('已恢复营业')
    loadShops()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

<template>
  <div class="shop-manage">
    <div class="header">
      <h2>店铺管理</h2>
      <el-button type="primary" @click="dialogVisible = true">创建店铺</el-button>
    </div>

    <el-table :data="shops" v-loading="loading" border>
      <el-table-column prop="shopName" label="店铺名称" />
      <el-table-column prop="address" label="地址" />
      <el-table-column prop="phone" label="联系电话" />
      <el-table-column label="审核状态">
        <template #default="{ row }">
          <el-tag :type="auditTagType(row.auditStatus)">
            {{ auditText(row.auditStatus) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="经营状态">
        <template #default="{ row }">
          <el-tag :type="businessTagType(row.businessStatus)">
            {{ businessText(row.businessStatus) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220">
        <template #default="{ row }">
          <el-button size="small" @click="handleEdit(row)">修改</el-button>
          <el-button
            size="small"
            type="warning"
            v-if="row.businessStatus !== 2 && row.businessStatus !== 3"
            @click="handleClose(row)"
          >临时闭店</el-button>
          <el-button
            size="small"
            type="success"
            v-if="row.businessStatus === 2"
            @click="handleOpen(row)"
          >恢复营业</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 创建/修改弹窗 -->
    <el-dialog v-model="dialogVisible" :title="editId ? '修改店铺' : '创建店铺'">
      <el-form :model="form">
        <el-form-item label="店铺名称">
          <el-input v-model="form.shopName" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="form.phone" />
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
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getShopList, createShop, updateShop, closeShop, openShop } from '@/api/shop'

const shops = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const form = reactive({ shopName: '', address: '', phone: '' })

const auditText = (s) => ['待审核', '已通过', '已拒绝'][s] ?? '未知'
const auditTagType = (s) => ['warning', 'success', 'danger'][s] ?? 'info'
const businessText = (s) => ['休息中', '营业中', '临时闭店', '已关店'][s] ?? '未知'
const businessTagType = (s) => ['info', 'success', 'warning', 'danger'][s] ?? 'info'

const loadShops = async () => {
  loading.value = true
  try {
    shops.value = await getShopList()
  } finally {
    loading.value = false
  }
}

const handleEdit = (row) => {
  editId.value = row.id
  form.shopName = row.shopName
  form.address = row.address
  form.phone = row.phone
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (editId.value) {
    await updateShop(editId.value, form)
    ElMessage.success('修改成功')
  } else {
    await createShop(form)
    ElMessage.success('创建成功，等待审核')
  }
  dialogVisible.value = false
  editId.value = null
  form.shopName = form.address = form.phone = ''
  loadShops()
}

const handleClose = async (row) => {
  await ElMessageBox.confirm('确定临时闭店？', '提示')
  await closeShop(row.id)
  ElMessage.success('已临时闭店')
  loadShops()
}

const handleOpen = async (row) => {
  await openShop(row.id)
  ElMessage.success('已恢复营业')
  loadShops()
}

onMounted(loadShops)
</script>
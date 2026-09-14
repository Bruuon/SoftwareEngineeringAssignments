<template>
  <div>
    <div class="toolbar">
      <div class="left">
        <el-select v-model="shopId" placeholder="请选择店铺" style="width: 220px;" @change="loadDishes">
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="请输入菜品名称"
          style="width: 220px; margin-left: 12px;"
          clearable
          @keyup.enter="loadDishes"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
      </div>
      <div class="actions">
        <el-button type="warning" :disabled="!shopId" @click="openDialog()">+ 新建菜品</el-button>
      </div>
    </div>

    <el-table :data="dishes" style="margin-top: 16px;" border v-loading="loading">
      <el-table-column prop="name" label="菜品名称" />
      <el-table-column prop="categoryName" label="菜品分类" />
      <el-table-column label="售价" width="120">
        <template #default="{ row }">¥{{ row.price }}</template>
      </el-table-column>
      <el-table-column prop="stock" label="库存" width="100" />
      <el-table-column label="售卖状态" width="120">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? '起售' : '停售' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">修改</el-button>
          <el-button link type="primary" @click="toggleStatus(row)">
            {{ row.status === 1 ? '停售' : '起售' }}
          </el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editId ? '修改菜品' : '新建菜品'" width="500px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="菜品名称">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="分类">
          <el-input v-model="form.categoryName" />
        </el-form-item>
        <el-form-item label="价格">
          <el-input-number v-model="form.price" :min="0.01" :precision="2" />
        </el-form-item>
        <el-form-item label="库存">
          <el-input-number v-model="form.stock" :min="0" />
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
import { Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { getMerchantShopList } from '@/api/shop'

const shops = ref([])
const shopId = ref(null)
const keyword = ref('')
const dishes = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const form = reactive({ name: '', categoryName: '', price: 0, stock: 0 })

const loadShops = async () => {
  try {
    shops.value = await getMerchantShopList()
    if (shops.value.length > 0) {
      shopId.value = shops.value[0].id
      loadDishes()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  }
}

const loadDishes = async () => {
  if (!shopId.value) return
  loading.value = true
  try {
    const result = await request.get(`/shops/${shopId.value}/products`, {
      params: { keyword: keyword.value, page: 1, pageSize: 50 }
    })
    dishes.value = result.records || result || []
  } catch (e) {
    ElMessage.error(e.message || '加载菜品失败')
  } finally {
    loading.value = false
  }
}

const openDialog = (row) => {
  if (row) {
    editId.value = row.id
    form.name = row.name
    form.categoryName = row.categoryName
    form.price = row.price
    form.stock = row.stock
  } else {
    editId.value = null
    form.name = ''
    form.categoryName = ''
    form.price = 0
    form.stock = 0
  }
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (!form.name.trim()) return ElMessage.warning('请输入菜品名称')
  try {
    if (editId.value) {
      await request.patch(`/merchant/products/${editId.value}`, form)
      ElMessage.success('修改成功')
    } else {
      await request.post(`/merchant/shops/${shopId.value}/products`, form)
      ElMessage.success('新建成功')
    }
    dialogVisible.value = false
    loadDishes()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const toggleStatus = async (row) => {
  const newStatus = row.status === 1 ? 0 : 1
  await request.patch(`/merchant/products/${row.id}/status`, { status: newStatus })
  ElMessage.success(newStatus === 1 ? '已起售' : '已停售')
  loadDishes()
}

const handleDelete = async (row) => {
  await ElMessageBox.confirm(`确定删除「${row.name}」？`, '提示')
  await request.delete(`/merchant/products/${row.id}`)
  ElMessage.success('删除成功')
  loadDishes()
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
}
.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
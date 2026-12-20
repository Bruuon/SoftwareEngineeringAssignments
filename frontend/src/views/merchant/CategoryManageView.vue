<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>分类管理</h1>
      </div>
    </header>
    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="shopId"
          placeholder="请选择店铺"
          class="shop-select"
          @change="loadCategories"
        >
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-select v-model="type" placeholder="类型" class="type-select" @change="loadCategories">
          <el-option label="菜品分类" :value="1" />
          <el-option label="套餐分类" :value="2" />
        </el-select>
      </div>
      <div class="actions">
        <el-button type="primary" :disabled="!shopId" @click="openDialog()">
          <AppIcon name="plus" :size="16" />新增分类
        </el-button>
      </div>
    </div>

    <WorkspaceTable :data="categories" v-loading="loading">
      <el-table-column prop="name" label="分类名称" min-width="160" />
      <el-table-column label="类型" width="120">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'primary' : 'success'">
            {{ row.type === 1 ? '菜品分类' : '套餐分类' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="100" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">修改</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog
      v-model="dialogVisible"
      :title="editId ? '修改分类' : '新增分类'"
      width="500px"
      align-center
    >
      <el-form :model="form" label-width="80px">
        <el-form-item label="分类名称">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.type">
            <el-radio :value="1">菜品分类</el-radio>
            <el-radio :value="2">套餐分类</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" />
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
import AppIcon from '@/components/ui/AppIcon.vue'
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'
import { getMerchantShopList } from '@/api/shop'

const shops = ref([])
const shopId = ref(null)
const type = ref(1)
const categories = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const form = reactive({ name: '', type: 1, sort: 0 })

const loadShops = async () => {
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred = shops.value.find((s) => s.businessStatus === 1) || shops.value[0]
      shopId.value = preferred.id
      loadCategories()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  }
}

const loadCategories = async () => {
  if (!shopId.value) {
    return
  }
  loading.value = true
  try {
    const list = await request.get(`/shops/${shopId.value}/categories`, {
      params: { type: type.value },
    })
    categories.value = list || []
  } catch (e) {
    ElMessage.error(e.message || '加载分类失败')
  } finally {
    loading.value = false
  }
}

const openDialog = (row) => {
  if (row) {
    editId.value = row.id
    form.name = row.name
    form.type = row.type
    form.sort = row.sort
  } else {
    editId.value = null
    form.name = ''
    form.type = type.value
    form.sort = 0
  }
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (!form.name.trim()) {
    return ElMessage.warning('请输入分类名称')
  }
  try {
    if (editId.value) {
      await request.patch(`/merchant/shops/${shopId.value}/categories/${editId.value}`, form)
      ElMessage.success('修改成功')
    } else {
      await request.post(`/merchant/shops/${shopId.value}/categories`, form)
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadCategories()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const handleDelete = async (row) => {
  await ElMessageBox.confirm(`确定删除分类「${row.name}」？`, '提示')
  try {
    await request.delete(`/merchant/shops/${shopId.value}/categories/${row.id}`)
    ElMessage.success('删除成功')
    loadCategories()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

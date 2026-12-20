<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>菜品管理</h1>
      </div>
    </header>
    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="shopId"
          placeholder="请选择店铺"
          class="shop-select"
          @change="onShopChange"
        >
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-select
          v-model="categoryFilter"
          placeholder="全部分类"
          clearable
          class="type-select"
          @change="loadDishes"
        >
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="请输入菜品名称"
          class="search-input"
          clearable
          @keyup.enter="loadDishes"
        >
          <template #prefix>
            <AppIcon name="search" :size="16" />
          </template>
        </el-input>
      </div>
      <div class="actions">
        <el-button type="primary" :disabled="!shopId" @click="openDialog()">
          <AppIcon name="plus" :size="16" />新建菜品
        </el-button>
      </div>
    </div>

    <WorkspaceTable :data="dishes" v-loading="loading">
      <el-table-column prop="name" label="菜品名称" min-width="160" />
      <el-table-column label="分类" width="150">
        <template #default="{ row }">
          {{ categoryName(row.categoryId) }}
        </template>
      </el-table-column>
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
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">修改</el-button>
          <el-button link type="primary" @click="toggleStatus(row)">
            {{ row.status === 1 ? '停售' : '起售' }}
          </el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog
      v-model="dialogVisible"
      :title="editId ? '修改菜品' : '新建菜品'"
      width="500px"
      align-center
    >
      <el-form :model="form" label-width="80px">
        <el-form-item label="菜品名称">
          <el-input v-model="form.name" placeholder="请输入菜品名称" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="价格">
          <el-input-number v-model="form.price" :min="0.01" :precision="2" />
        </el-form-item>
        <el-form-item label="库存">
          <el-input-number v-model="form.stock" :min="0" />
        </el-form-item>
        <el-form-item label="菜品图片">
          <div class="image-uploader">
            <div class="image-preview">
              <span v-if="!form.image || previewBroken">图片预览</span>
              <img
                v-else
                :src="normalizeImagePath(form.image)"
                alt="菜品图片预览"
                @error="previewBroken = true"
              />
            </div>
            <el-upload
              accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
              :auto-upload="false"
              :show-file-list="false"
              :disabled="uploading"
              @change="handleImageChange"
            >
              <el-button type="primary" :disabled="uploading">选择图片</el-button>
            </el-upload>
            <span v-if="uploading" class="uploading">正在上传</span>
            <div v-if="uploadError" class="upload-error">{{ uploadError }}</div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :disabled="uploading" @click="handleSubmit">确定</el-button>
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
import { uploadImage } from '@/api/merchantProduct'

const shops = ref([])
const shopId = ref(null)
const categories = ref([])
const categoryFilter = ref(null)
const keyword = ref('')
const dishes = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const uploading = ref(false)
const uploadError = ref('')
const previewBroken = ref(false)
const form = reactive({ name: '', categoryId: null, price: 0, stock: 0, image: '' })

const categoryName = (id) => {
  const c = categories.value.find((item) => item.id === id)
  return c ? c.name : '-'
}

const loadShops = async () => {
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred = shops.value.find((s) => s.businessStatus === 1) || shops.value[0]
      shopId.value = preferred.id
      await loadCategories()
      loadDishes()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  }
}

const loadCategories = async () => {
  if (!shopId.value) {
    return
  }
  try {
    categories.value =
      (await request.get(`/shops/${shopId.value}/categories`, {
        params: { type: 1 },
      })) || []
  } catch (e) {
    ElMessage.error(e.message || '加载分类失败')
  }
}

const loadDishes = async () => {
  if (!shopId.value) {
    return
  }
  loading.value = true
  try {
    const result = await request.get(`/shops/${shopId.value}/products`, {
      params: {
        categoryId: categoryFilter.value || undefined,
        page: 1,
        pageSize: 50,
      },
    })
    dishes.value = result.records || result || []
  } catch (e) {
    ElMessage.error(e.message || '加载菜品失败')
  } finally {
    loading.value = false
  }
}

const onShopChange = async () => {
  categoryFilter.value = null
  await loadCategories()
  loadDishes()
}

const openDialog = (row) => {
  if (row) {
    editId.value = row.id
    form.name = row.name
    form.categoryId = row.categoryId
    form.price = row.price
    form.stock = row.stock
    form.image = row.image || ''
  } else {
    editId.value = null
    form.name = ''
    form.categoryId = null
    form.price = 0
    form.stock = 0
    form.image = ''
  }
  uploadError.value = ''
  previewBroken.value = false
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (uploading.value) {
    return
  }
  if (!form.name.trim()) {
    return ElMessage.warning('请输入菜品名称')
  }
  if (!form.categoryId) {
    return ElMessage.warning('请选择分类')
  }
  if (form.price <= 0) {
    return ElMessage.warning('价格必须大于0')
  }

  try {
    if (editId.value) {
      await request.patch(`/merchant/products/${editId.value}`, {
        categoryId: form.categoryId,
        name: form.name,
        price: form.price,
        stock: form.stock,
        image: form.image || null,
      })
      ElMessage.success('修改成功')
    } else {
      await request.post(`/merchant/shops/${shopId.value}/products`, {
        categoryId: form.categoryId,
        name: form.name,
        price: form.price,
        stock: form.stock,
        image: form.image || null,
        status: 0,
      })
      ElMessage.success('新建成功')
    }
    dialogVisible.value = false
    loadDishes()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const handleImageChange = async (uploadFile) => {
  const file = uploadFile?.raw || uploadFile
  uploadError.value = ''
  if (uploading.value || !file) {
    return
  }
  if (!isAllowedImage(file)) {
    uploadError.value = '只能选择 jpg、jpeg、png、webp 图片'
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    uploadError.value = '图片大小不能超过5MB'
    return
  }

  uploading.value = true
  try {
    const imageUrl = await uploadImage(file)
    form.image = imageUrl
    previewBroken.value = false
  } catch (e) {
    uploadError.value = e.message || '图片上传失败'
  } finally {
    uploading.value = false
  }
}

const isAllowedImage = (file) => {
  const type = String(file.type || '').toLowerCase()
  const name = String(file.name || '').toLowerCase()
  const validType = ['image/jpeg', 'image/png', 'image/webp'].includes(type)
  const validExtension = /\.(jpg|jpeg|png|webp)$/.test(name)
  return validType && validExtension
}

const normalizeImagePath = (path) => {
  if (!path) {
    return ''
  }
  if (/^(https?:)?\/\//.test(path) || path.startsWith('/')) {
    return path
  }
  return `/${path}`
}

const toggleStatus = async (row) => {
  const newStatus = row.status === 1 ? 0 : 1
  try {
    await request.patch(`/merchant/products/${row.id}`, { status: newStatus })
    ElMessage.success(newStatus === 1 ? '已起售' : '已停售')
    loadDishes()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const handleDelete = async (row) => {
  await ElMessageBox.confirm(`确定删除「${row.name}」？`, '提示')
  try {
    await request.delete(`/merchant/products/${row.id}`)
    ElMessage.success('删除成功')
    loadDishes()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.image-uploader {
  display: grid;
  justify-items: start;
  gap: 10px;
}
.uploading {
  color: var(--ink-secondary);
}
.upload-error {
  color: var(--status-clay);
}
.image-preview {
  width: 160px;
  aspect-ratio: 4 / 3;
  height: auto;
  border-radius: var(--radius-control);
  background: var(--bg-subtle);
  color: var(--ink-muted);
  display: grid;
  place-items: center;
  overflow: hidden;
}
.image-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
</style>

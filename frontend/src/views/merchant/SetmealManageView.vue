<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>套餐管理</h1>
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
      </div>
      <div class="actions">
        <el-button type="primary" :disabled="!shopId" @click="openDialog()">
          <AppIcon name="plus" :size="16" />新建套餐
        </el-button>
      </div>
    </div>

    <div v-if="!loadingShops && shops.length === 0" class="empty">请先创建店铺</div>

    <WorkspaceTable v-else :data="setmeals" v-loading="loading">
      <el-table-column prop="name" label="套餐名称" min-width="160" />
      <el-table-column label="分类" width="150">
        <template #default="{ row }">{{ categoryName(row.categoryId) }}</template>
      </el-table-column>
      <el-table-column label="售价" width="120">
        <template #default="{ row }">¥{{ row.price }}</template>
      </el-table-column>
      <el-table-column label="包含菜品">
        <template #default="{ row }">
          <span v-for="(d, i) in row.dishes || []" :key="d.dishId"
            >{{ i > 0 ? '、' : '' }}{{ d.dishName }} ×{{ d.copies }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="售卖状态" width="120">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">{{
            row.status === 1 ? '起售' : '停售'
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">修改</el-button>
          <el-button link type="primary" @click="toggleStatus(row)">{{
            row.status === 1 ? '停售' : '起售'
          }}</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-dialog
      v-model="dialogVisible"
      :title="editId ? '修改套餐' : '新建套餐'"
      width="560px"
      align-center
    >
      <el-form :model="form" label-width="80px">
        <el-form-item label="套餐名称">
          <el-input v-model="form.name" placeholder="请输入套餐名称" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select
            v-model="form.categoryId"
            placeholder="请选择套餐分类"
            no-data-text="该店尚无套餐分类，请先在分类管理中新建（类型选：套餐分类）"
            style="width: 100%"
          >
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="售价">
          <el-input-number v-model="form.price" :min="0.01" :precision="2" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" placeholder="选填" />
        </el-form-item>
        <el-form-item label="菜品">
          <div class="dish-rows">
            <div v-for="(line, index) in form.dishes" :key="index" class="dish-row">
              <el-select
                v-model="line.dishId"
                data-role="dish"
                placeholder="选择菜品"
                no-data-text="该店尚无菜品，请先在菜品管理中新建"
                style="width: 220px"
              >
                <el-option
                  v-for="d in dishOptions"
                  :key="d.id"
                  :label="`${d.name}（¥${d.price}）`"
                  :value="d.id"
                />
              </el-select>
              <el-input-number v-model="line.copies" data-role="copies" :min="1" />
              <el-button link type="danger" @click="form.dishes.splice(index, 1)">移除</el-button>
            </div>
            <el-button @click="form.dishes.push({ dishId: null, copies: 1 })">添加菜品</el-button>
          </div>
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
import { getMerchantShopList } from '@/api/shop'
import { getCategories, getProducts } from '@/api/customerShop'
import { createSetmeal, deleteSetmeal, getSetmeals, updateSetmeal } from '@/api/setmeal'

const shops = ref([])
const shopId = ref(null)
const categories = ref([])
const dishOptions = ref([])
const setmeals = ref([])
const loadingShops = ref(true)
const loading = ref(false)
const dialogVisible = ref(false)
const editId = ref(null)
const form = reactive({ name: '', categoryId: null, price: 0, description: '', dishes: [] })

const categoryName = (id) => categories.value.find((c) => c.id === id)?.name || '-'

const loadShops = async () => {
  loadingShops.value = true
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred = shops.value.find((s) => s.businessStatus === 1) || shops.value[0]
      shopId.value = preferred.id
      await onShopChange()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  } finally {
    loadingShops.value = false
  }
}

// 套餐分类是 type=2；菜品下拉按后端上限（100）拉一页，店铺菜品数量有限
const onShopChange = async () => {
  if (!shopId.value) {
    return
  }
  try {
    const [cats, products] = await Promise.all([
      getCategories(shopId.value, 2),
      getProducts(shopId.value, { page: 1, pageSize: 100 }),
    ])
    categories.value = cats || []
    dishOptions.value = products?.records || []
  } catch (e) {
    ElMessage.error(e.message || '加载分类失败')
  }
  await loadSetmeals()
}

const loadSetmeals = async () => {
  if (!shopId.value) {
    return
  }
  loading.value = true
  try {
    const result = await getSetmeals(shopId.value, { page: 1, pageSize: 50 })
    setmeals.value = result?.records || []
  } catch (e) {
    ElMessage.error(e.message || '加载套餐失败')
  } finally {
    loading.value = false
  }
}

const openDialog = (row) => {
  editId.value = row ? row.id : null
  form.name = row ? row.name : ''
  form.categoryId = row ? row.categoryId : null
  form.price = row ? Number(row.price) : 0
  form.description = row ? row.description || '' : ''
  form.dishes = row ? (row.dishes || []).map((d) => ({ dishId: d.dishId, copies: d.copies })) : []
  dialogVisible.value = true
}

const handleSubmit = async () => {
  if (!form.name.trim()) {
    return ElMessage.warning('请输入套餐名称')
  }
  if (!form.categoryId) {
    return ElMessage.warning('请选择分类')
  }
  const dishes = form.dishes
    .filter((d) => d.dishId)
    .map((d) => ({ dishId: d.dishId, copies: d.copies || 1 }))
  if (dishes.length === 0) {
    return ElMessage.warning('套餐至少包含一个菜品')
  }
  const payload = {
    name: form.name.trim(),
    categoryId: form.categoryId,
    price: form.price,
    description: form.description.trim() || null,
    dishes,
  }
  try {
    if (editId.value) {
      await updateSetmeal(editId.value, payload)
      ElMessage.success('修改成功')
    } else {
      await createSetmeal(shopId.value, payload)
      ElMessage.success('创建成功')
    }
    dialogVisible.value = false
    await loadSetmeals()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const toggleStatus = async (row) => {
  try {
    await updateSetmeal(row.id, { status: row.status === 1 ? 0 : 1 })
    ElMessage.success(row.status === 1 ? '已停售' : '已起售')
    await loadSetmeals()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const handleDelete = async (row) => {
  await ElMessageBox.confirm(`确定删除套餐「${row.name}」？`, '提示')
  try {
    await deleteSetmeal(row.id)
    ElMessage.success('已删除')
    await loadSetmeals()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.dish-rows {
  display: grid;
  width: 100%;
  gap: 10px;
}

.dish-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
</style>

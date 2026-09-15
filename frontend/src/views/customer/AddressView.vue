<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>收货地址</h1>
        <p>管理下单时使用的收货信息</p>
      </div>
      <el-button @click="$router.back()">返回</el-button>
    </div>

    <div class="content">
      <el-card class="form-card">
        <h2>新增地址</h2>
        <el-form @submit.prevent>
          <el-form-item>
            <el-input v-model="form.consignee" placeholder="收货人" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.phone" placeholder="请输入 11 位手机号" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.region" placeholder="所在地区" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.addressDetail" placeholder="详细地址" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.label" placeholder="标签" />
          </el-form-item>
          <el-form-item>
            <el-checkbox v-model="form.isDefault">设为默认地址</el-checkbox>
          </el-form-item>
          <div v-if="validationMessages.length" class="validation">
            <p v-for="message in validationMessages" :key="message">{{ message }}</p>
          </div>
          <div v-if="actionError" class="state error">{{ actionError }}</div>
          <el-button type="primary" :disabled="saving" @click="handleCreate">
            保存地址
          </el-button>
        </el-form>
      </el-card>

      <section class="list">
        <div v-if="loading" class="state">加载中</div>
        <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
        <el-empty v-else-if="addresses.length === 0" description="暂无地址" />

        <el-card v-for="address in addresses" v-else :key="address.id" class="address-card">
          <div class="address-main">
            <div>
              <div class="title-row">
                <strong>{{ address.consignee }}</strong>
                <span>{{ address.phone }}</span>
                <span v-if="address.label" class="tag">{{ address.label }}</span>
                <span v-if="isDefault(address)" class="default-tag">默认</span>
              </div>
              <p>{{ address.region }} {{ address.addressDetail }}</p>
            </div>
            <div class="address-actions">
              <el-button
                v-if="!isDefault(address)"
                type="primary"
                @click="handleSetDefault(address.id)"
              >
                设为默认
              </el-button>
              <el-button v-if="!isDefault(address)" type="danger" @click="handleDelete(address.id)">
                删除
              </el-button>
            </div>
          </div>
        </el-card>
      </section>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  createAddress,
  deleteAddress,
  getAddresses,
  setDefaultAddress,
} from '../../api/address'

const loading = ref(false)
const saving = ref(false)
const operating = ref(false)
const errorMessage = ref('')
const actionError = ref('')
const validationMessages = ref([])
const addresses = ref([])

const form = reactive({
  consignee: '',
  phone: '',
  region: '',
  addressDetail: '',
  label: '',
  isDefault: false,
})

const loadAddresses = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    addresses.value = await getAddresses() || []
  } catch (error) {
    errorMessage.value = error?.message || '地址加载失败'
    addresses.value = []
  } finally {
    loading.value = false
  }
}

const isDefault = (address) => address.isDefault === 1 || address.isDefault === true

const resetForm = () => {
  form.consignee = ''
  form.phone = ''
  form.region = ''
  form.addressDetail = ''
  form.label = ''
  form.isDefault = false
}

const validateForm = () => {
  const messages = []
  if (!form.consignee.trim()) messages.push('请填写收货人')
  if (!form.phone.trim()) {
    messages.push('请填写手机号')
  } else if (!/^1[3-9]\d{9}$/.test(form.phone.trim())) {
    messages.push('请输入 11 位手机号')
  }
  if (!form.addressDetail.trim()) messages.push('请填写详细地址')
  validationMessages.value = messages
  return messages.length === 0
}

const handleCreate = async () => {
  actionError.value = ''
  if (saving.value) return
  if (!validateForm()) return

  saving.value = true
  try {
    await createAddress({
      consignee: form.consignee.trim(),
      phone: form.phone.trim(),
      region: form.region.trim(),
      addressDetail: form.addressDetail.trim(),
      label: form.label.trim(),
      isDefault: form.isDefault ? 1 : 0,
    })
    resetForm()
    await loadAddresses()
  } catch (error) {
    actionError.value = error?.message || '地址保存失败'
  } finally {
    saving.value = false
  }
}

const handleSetDefault = async (id) => {
  actionError.value = ''
  if (operating.value) return
  operating.value = true
  try {
    await setDefaultAddress(id)
    await loadAddresses()
  } catch (error) {
    actionError.value = error?.message || '设置默认地址失败'
  } finally {
    operating.value = false
  }
}

const handleDelete = async (id) => {
  actionError.value = ''
  if (operating.value) return
  operating.value = true
  try {
    await deleteAddress(id)
    await loadAddresses()
  } catch (error) {
    actionError.value = error?.message || '删除地址失败'
  } finally {
    operating.value = false
  }
}

onMounted(loadAddresses)
</script>

<style scoped>
.page {
  min-height: 100%;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin: 0 0 22px;
}
.header h1 {
  margin: 0;
  font-size: 24px;
}
.header p {
  margin: 8px 0 0;
  color: var(--app-muted);
}
.content {
  display: grid;
  grid-template-columns: 360px 1fr;
  gap: 18px;
}
.form-card h2 {
  margin: 0 0 16px;
  font-size: 18px;
}
.list {
  display: grid;
  align-content: flex-start;
  gap: 16px;
}
.state {
  padding: 34px;
  text-align: center;
  color: var(--app-muted);
  background: #fff;
  border-radius: var(--app-radius);
}
.error,
.validation {
  color: #f56c6c;
}
.validation p {
  margin: 4px 0;
}
.address-main {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
.title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.address-main p {
  margin: 10px 0 0;
  color: var(--app-muted);
}
.tag,
.default-tag {
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 999px;
}
.tag {
  background: #fff3cf;
  color: #c47a00;
}
.default-tag {
  background: #eaf8ef;
  color: #0f9860;
}
.address-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-content: flex-start;
}
@media (max-width: 820px) {
  .header {
    display: block;
  }

  .content,
  .address-main {
    display: block;
  }
  .form-card {
    margin-bottom: 16px;
  }
  .address-actions {
    justify-content: flex-start;
    margin-top: 12px;
  }
}
</style>

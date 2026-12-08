<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">ADDRESS BOOK</span>
        <h1>收货地址</h1>
      </div>
      <el-button @click="$router.back()">返回</el-button>
    </div>

    <div class="content">
      <el-card class="form-card">
        <h2>新增地址</h2>
        <el-form label-position="top" @submit.prevent="handleCreate">
          <el-form-item label="收货人">
            <el-input v-model="form.consignee" placeholder="收货人" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" placeholder="请输入 11 位手机号" />
          </el-form-item>
          <el-form-item label="所在地区">
            <el-input v-model="form.region" placeholder="所在地区" />
          </el-form-item>
          <el-form-item label="详细地址">
            <el-input v-model="form.addressDetail" placeholder="详细地址" />
          </el-form-item>
          <el-form-item label="标签">
            <el-input v-model="form.label" placeholder="标签" />
          </el-form-item>
          <el-form-item>
            <MomentsInkSwitch v-model="form.isDefault" aria-label="设为默认地址">
              设为默认地址
            </MomentsInkSwitch>
          </el-form-item>
          <div v-if="validationMessages.length" class="validation">
            <p v-for="message in validationMessages" :key="message">{{ message }}</p>
          </div>
          <div v-if="actionError" class="state error">{{ actionError }}</div>
          <button
            type="submit"
            class="action primary"
            :disabled="saving"
            @click.prevent="handleCreate"
          >
            保存地址
          </button>
        </el-form>
      </el-card>

      <section class="list">
        <div v-if="loading" class="state">加载中</div>
        <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
        <el-empty v-else-if="addresses.length === 0" description="暂无地址">
          <template #image><AppIcon name="map-pin" :size="30" /></template>
        </el-empty>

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
              <MomentsInkSwitch
                v-if="!isDefault(address)"
                as-button
                :model-value="false"
                :disabled="operating"
                :aria-label="`将 ${address.consignee} 的地址设为默认`"
                @change="handleSetDefault(address.id)"
                >设为默认</MomentsInkSwitch
              >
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
import AppIcon from '../../components/ui/AppIcon.vue'
import { onMounted, reactive, ref } from 'vue'
import { createAddress, deleteAddress, getAddresses, setDefaultAddress } from '../../api/address'

import MomentsInkSwitch from '../../components/moments/MomentsInkSwitch.vue'
import './customer.css'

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
    addresses.value = (await getAddresses()) || []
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
  if (!form.consignee.trim()) {
    messages.push('请填写收货人')
  }
  if (!form.phone.trim()) {
    messages.push('请填写手机号')
  } else if (!/^1[3-9]\d{9}$/.test(form.phone.trim())) {
    messages.push('请输入 11 位手机号')
  }
  if (!form.addressDetail.trim()) {
    messages.push('请填写详细地址')
  }
  validationMessages.value = messages
  return messages.length === 0
}

const handleCreate = async () => {
  actionError.value = ''
  if (saving.value) {
    return
  }
  if (!validateForm()) {
    return
  }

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
  if (operating.value) {
    return
  }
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
  if (operating.value) {
    return
  }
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
.content {
  display: grid;
  align-items: start;
  grid-template-columns: minmax(280px, 0.8fr) minmax(0, 1.2fr);
  gap: 20px;
}

.form-card h2 {
  margin-bottom: 18px;
}

.list {
  display: grid;
  gap: 16px;
}

.validation {
  margin-bottom: 14px;
  color: var(--status-clay);
}

.title-row,
.address-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.title-row span {
  color: var(--ink-secondary);
  font-size: 13px;
}

.address-main p {
  margin: 8px 0;
  color: var(--ink-secondary);
}

.tag,
.default-tag {
  padding: 2px 8px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
}

.title-row .default-tag {
  background: var(--status-sage-bg);
  color: var(--status-sage);
}

.address-actions:not(:empty) {
  margin-top: 12px;
  padding-top: 14px;
  border-top: 1px solid var(--border-hairline);
  justify-content: space-between;
}

@media (max-width: 760px) {
  .content {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>

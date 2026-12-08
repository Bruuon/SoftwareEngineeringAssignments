<template>
  <article class="product-card">
    <div class="product-image">
      <img
        v-if="item.image && !imageFailed"
        :src="imagePath"
        :alt="item.name"
        loading="lazy"
        @error="imageFailed = true"
      />
      <AppIcon v-else :name="setmeal ? 'package' : 'utensils'" :size="32" />
    </div>
    <div class="product-info">
      <h3>{{ item.name }}</h3>
      <p v-if="item.description" class="desc">{{ item.description }}</p>
      <p v-if="setmeal" class="meta">{{ dishes }}</p>
      <p v-else class="meta">库存 {{ item.stock }} · {{ saleStatus }}</p>
      <div class="product-foot">
        <strong class="price">￥{{ Number(item.price || 0).toFixed(2) }}</strong>
        <button
          type="button"
          class="icon-action"
          :title="label"
          :aria-label="`${label} · ${item.name}`"
          :disabled="disabled || loading"
          @click="$emit('add', $event)"
        >
          <AppIcon :name="loading ? 'loader' : 'plus'" :class="{ spinning: loading }" :size="17" />
          <span class="visually-hidden">{{ label }}</span>
        </button>
      </div>
    </div>
  </article>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import AppIcon from '../../components/ui/AppIcon.vue'

const props = defineProps({
  item: { type: Object, required: true },
  setmeal: Boolean,
  disabled: Boolean,
  loading: Boolean,
  label: { type: String, required: true },
})
defineEmits(['add'])

const imageFailed = ref(false)
const imagePath = computed(() => {
  const path = props.item.image || ''
  return /^(https?:)?\//.test(path) ? path : `/${path}`
})
const dishes = computed(() =>
  (props.item.dishes || []).map((dish) => `${dish.dishName} ×${dish.copies}`).join(' · '),
)
const saleStatus = computed(() => {
  if (props.item.stock <= 0) {
    return '已售罄'
  }
  return props.item.status === 1 ? '上架' : '已下架'
})

watch(
  () => props.item.image,
  () => {
    imageFailed.value = false
  },
)
</script>

<style scoped>
.product-card {
  display: grid;
  grid-template-columns: minmax(88px, 34%) minmax(0, 1fr);
  gap: 16px;
  padding: 14px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.product-image {
  display: grid;
  place-items: center;
  min-height: 126px;
  overflow: hidden;
  border-radius: 14px;
  background: var(--bg-subtle);
  color: var(--ink-muted);
}

.product-image img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.product-info {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.product-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  margin-top: auto;
  padding-top: 10px;
}

.product-foot .price {
  font-size: 18px;
  font-weight: 700;
  color: var(--ink-primary);
}

.product-foot .icon-action {
  width: 36px;
  height: 36px;
  min-height: 36px;
}

.spinning {
  animation: menu-spin 800ms linear infinite;
}

@keyframes menu-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .spinning {
    animation: none;
  }
}
</style>

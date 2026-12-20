<template>
  <article class="product-card" :class="{ selected: quantity > 0 }">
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
        <div class="quantity-controls" :aria-busy="Boolean(pending)">
          <template v-if="quantity > 0">
            <button
              type="button"
              class="icon-action decrease"
              :aria-label="`减少数量 · ${item.name}`"
              :disabled="Boolean(pending)"
              @click="$emit('decrease')"
            >
              <AppIcon
                :name="pending === -1 ? 'loader' : 'minus'"
                :class="{ spinning: pending === -1 }"
                :size="18"
              />
            </button>
            <output class="quantity" :aria-label="`${item.name}已选份数`">{{ quantity }}</output>
          </template>
          <button
            type="button"
            class="icon-action increase"
            :title="label"
            :aria-label="`${label} · ${item.name}`"
            :disabled="Boolean(addBlocked || pending)"
            @click="$emit('add', $event)"
          >
            <AppIcon
              :name="pending === 1 ? 'loader' : 'plus'"
              :class="{ spinning: pending === 1 }"
              :size="18"
            />
            <span class="visually-hidden">{{ label }}</span>
          </button>
        </div>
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
  quantity: { type: Number, default: 0 },
  pending: { type: Number, default: 0 },
  addBlocked: { type: String, default: '' },
})
defineEmits(['add', 'decrease'])

const label = computed(() => {
  if (props.addBlocked) return props.addBlocked
  if (props.quantity > 0) return '增加数量'
  return props.setmeal ? '套餐加入购物车' : '加入购物车'
})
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
  grid-template-columns: 32% minmax(0, 1fr);
  gap: 14px;
  padding: 14px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  transition: border-color 180ms ease;
}

.product-card.selected {
  border-color: color-mix(in srgb, var(--accent-amber) 65%, var(--bg-surface));
}

.product-image {
  position: relative;
  display: grid;
  place-items: center;
  align-self: stretch;
  min-height: 126px;
  overflow: hidden;
  border-radius: 14px;
  background: var(--bg-subtle);
  color: var(--ink-muted);
}

.product-image img {
  position: absolute;
  inset: 0;
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.product-info {
  container-type: inline-size;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.product-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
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
  white-space: nowrap;
}

.quantity-controls {
  display: flex;
  align-items: center;
  margin-left: auto;
}

.quantity {
  min-width: 28px;
  text-align: center;
  font-size: 16px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.product-foot .icon-action {
  width: 36px;
  height: 36px;
  min-height: 36px;
  touch-action: manipulation;
  color: var(--on-amber);
}

.product-foot .increase {
  background: var(--accent-amber);
}

.product-foot .decrease {
  border: 1.5px solid var(--accent-amber);
  background: var(--bg-surface);
}

.quantity-controls :deep(svg) {
  stroke-width: 2.5;
}

@media (hover: hover) {
  .product-foot .increase:hover:not(:disabled) {
    background: var(--accent-amber-hover);
  }

  .product-foot .decrease:hover:not(:disabled) {
    background: var(--accent-amber-soft);
  }
}

@container (max-width: 180px) {
  .product-foot .price {
    font-size: 16px;
  }

  .product-foot .icon-action {
    width: 32px;
    height: 32px;
    min-height: 32px;
  }
}

@media (max-width: 360px) {
  .product-card {
    grid-template-columns: 29% minmax(0, 1fr);
    padding: 10px;
    gap: 10px;
  }
}

@media (prefers-reduced-motion: no-preference) {
  .decrease,
  .quantity {
    animation: reveal-quantity 200ms var(--spring);
  }
}

@keyframes reveal-quantity {
  from {
    opacity: 0;
    translate: 12px 0;
  }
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

<template>
  <span class="brand">
    <span class="brand-mark"><AppIcon name="cloche" :size="24" /></span>
    <span>eleme·lite</span>
  </span>
</template>

<script setup>
import AppIcon from './AppIcon.vue'
</script>

<style scoped>
.brand,
.brand-mark {
  display: inline-flex;
  align-items: center;
}

.brand {
  gap: 10px;
  color: var(--ink-primary);
  font-size: 23px;
  font-weight: 700;
  line-height: 1;
  letter-spacing: -0.06em;
  white-space: nowrap;
}

.brand-mark {
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--bg-espresso);
  color: var(--on-espresso);
}
</style>

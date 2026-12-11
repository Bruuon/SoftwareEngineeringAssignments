<template>
  <span v-if="REFUND_STATUS[status]" class="refund-tag" data-testid="refund-status">
    {{ REFUND_STATUS[status] }}
  </span>
</template>

<script setup>
import { REFUND_STATUS } from '../../utils/refund'

defineProps({ status: String })
</script>

<style scoped>
.refund-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 999px;
  background: #fef3f2;
  color: #a61b16;
  font-size: 0.78rem;
  font-weight: 600;
  white-space: nowrap;
}
</style>

<template>
  <el-table class="workspace-table" :cell-style="columnLabel">
    <slot />
  </el-table>
</template>

<script setup>
// 手机上的每一行独立显示，字段名沿用同一列的表头。
function columnLabel({ column }) {
  return { '--column-label': JSON.stringify(column.label || '') }
}
</script>

<style scoped>
@media (max-width: 720px) {
  .workspace-table :deep(.el-table__header-wrapper) {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }

  .workspace-table :deep(.el-scrollbar__view),
  .workspace-table :deep(.el-table__body),
  .workspace-table :deep(tbody) {
    display: block;
    width: 100% !important;
  }

  .workspace-table :deep(colgroup),
  .workspace-table :deep(.el-table__inner-wrapper::before) {
    display: none;
  }

  .workspace-table :deep(.el-table__row) {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
    gap: 12px;
    padding: 16px;
    border-bottom: 1px solid var(--border-hairline);
  }

  .workspace-table :deep(.el-table__row:last-child) {
    border-bottom: 0;
  }

  .workspace-table :deep(td.el-table__cell) {
    display: grid;
    gap: 3px;
    min-width: 0;
    padding: 0;
    border: 0;
  }

  .workspace-table :deep(td.el-table__cell::before) {
    position: static;
    width: auto;
    height: auto;
    color: var(--ink-muted);
    font-size: 13px;
    line-height: 1.4;
    box-shadow: none;
    content: var(--column-label);
  }

  .workspace-table :deep(td:first-child),
  .workspace-table :deep(td:last-child) {
    grid-column: 1 / -1;
  }

  .workspace-table :deep(td:first-child .cell) {
    color: var(--ink-primary);
    font-weight: 700;
  }

  .workspace-table :deep(td .cell) {
    padding: 0;
    white-space: normal;
    overflow-wrap: anywhere;
  }

  .workspace-table :deep(.el-table__empty-block) {
    width: 100% !important;
  }
}
</style>

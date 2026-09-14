<template>
  <div class="page">
    <div class="header">
      <h1>我的订单</h1>
      <el-button @click="$router.back()">返回</el-button>
    </div>
    <el-card>
      <p>订单列表待实现</p>
    </el-card>
  </div>
</template>

<script setup>
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f6f7f9;
  padding: 24px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  max-width: 1200px;
  margin: 0 auto 24px;
}
.header h1 {
  margin: 0;
  font-size: 22px;
}
</style>
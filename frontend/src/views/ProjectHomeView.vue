<script setup lang="ts">
const modules = [
  'Vue 3 / Vite 前端工程',
  '5173 端口与 /api 代理',
  'Axios、Pinia、Vue Router、Element Plus 基础依赖',
  '前端目录与 Git 协作规范',
]
</script>

<template>
  <main class="page">
    <section class="hero">
      <p class="eyebrow">模块二已初始化</p>
      <h1>智慧农业综合管理平台</h1>
      <p class="description">
        前端工程已就绪。后端服务启动在 8080 端口后，所有 <code>/api</code> 请求会由 Vite 自动转发。
      </p>
    </section>

    <el-card shadow="never" class="card">
      <template #header>工程化交付内容</template>
      <ul>
        <li v-for="module in modules" :key="module">{{ module }}</li>
      </ul>
    </el-card>
  </main>
</template>

<style scoped>
.page {
  width: min(760px, calc(100% - 32px));
  margin: 0 auto;
  padding: 96px 0;
}

.hero {
  margin-bottom: 28px;
}

.eyebrow {
  margin: 0 0 12px;
  color: #16a34a;
  font-size: 14px;
  font-weight: 700;
}

h1 {
  margin: 0;
  font-size: clamp(30px, 5vw, 44px);
}

.description {
  max-width: 620px;
  color: #64748b;
  font-size: 16px;
  line-height: 1.8;
}

.card :deep(.el-card__header) {
  font-weight: 700;
}

ul {
  margin: 0;
  padding-left: 20px;
  color: #475569;
  line-height: 2;
}
</style>

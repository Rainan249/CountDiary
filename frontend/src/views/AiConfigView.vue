<script setup lang="ts">
import { useRouter } from 'vue-router'
import AiConfigPanel from '@/components/panels/AiConfigPanel.vue'

const router = useRouter()

function backToDashboard(): void {
  void router.push({ name: 'dashboard' })
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>AI 模型配置</h1>
        <p>配置大模型的 API 地址、密钥与当前生效模型，AI 记账、诊断与预算建议均依赖此配置</p>
      </div>
    </header>

    <div class="card ai-config-card">
      <AiConfigPanel :active="true" @close="backToDashboard" />
    </div>
  </div>
</template>

<style scoped>
.ai-config-card {
  max-width: 620px;
  padding: 22px;
}
</style>

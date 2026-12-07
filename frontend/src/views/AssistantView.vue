<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getAiConfig } from '@/api'
import AiChatPanel from '@/components/panels/AiChatPanel.vue'

const router = useRouter()
const modelName = ref<string>()

onMounted(async () => {
  try {
    modelName.value = (await getAiConfig()).modelName
  } catch {
    // 未配置模型时静默降级，面板显示「未配置」
  }
})

function openConfig(): void {
  void router.push({ name: 'ai-config' })
}
</script>

<template>
  <div class="page assistant-page">
    <div class="card assistant-card">
      <AiChatPanel :model-name="modelName" @open-config="openConfig" />
    </div>
  </div>
</template>

<style scoped>
.assistant-page {
  display: flex;
  height: calc(100vh - 132px);
  min-height: 420px;
}

.assistant-card {
  display: flex;
  flex: 1;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
}
</style>

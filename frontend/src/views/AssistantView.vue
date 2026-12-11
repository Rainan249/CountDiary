<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getAiConfig } from '@/api'
import type { AiConfig } from '@/types'
import AiChatPanel from '@/components/panels/AiChatPanel.vue'

const router = useRouter()
const aiConfig = ref<AiConfig | null>(null)
const aiConfigured = computed(() =>
  Boolean(aiConfig.value?.hasApiKey && aiConfig.value.modelName),
)

onMounted(async () => {
  try {
    aiConfig.value = await getAiConfig()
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
      <AiChatPanel
        :model-name="aiConfig?.modelName"
        :configured="aiConfigured"
        :using-default="Boolean(aiConfig?.usingDefault)"
        @open-config="openConfig"
      />
    </div>
  </div>
</template>

<style scoped>
.assistant-page {
  display: flex;
  height: calc(100vh - 132px);
  height: calc(100dvh - 132px);
  min-height: 420px;
}

.assistant-card {
  display: flex;
  flex: 1;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  background: transparent;
  border: 0;
  box-shadow: none;
}

@media (max-width: 1000px) {
  .assistant-page {
    height: auto;
    min-height: 0;
    padding-bottom: 0;
  }

  .assistant-card {
    height: calc(100dvh - 186px);
    min-height: 340px;
  }
}

@media (max-width: 860px) {
  .assistant-card {
    height: calc(100dvh - 178px);
  }
}

@media (max-width: 720px) {
  .assistant-card {
    height: calc(100dvh - 170px);
    min-height: 320px;
  }
}
</style>

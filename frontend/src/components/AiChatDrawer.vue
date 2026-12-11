<script setup lang="ts">
import AiChatPanel from '@/components/panels/AiChatPanel.vue'

const visible = defineModel<boolean>({ default: false })
const props = defineProps<{ modelName?: string; configured?: boolean; usingDefault?: boolean }>()
const emit = defineEmits<{ 'open-config': [] }>()
</script>

<template>
  <el-drawer v-model="visible" size="min(420px, 100vw)" :with-header="false" class="ai-drawer">
    <AiChatPanel
      :model-name="props.modelName"
      :configured="props.configured"
      :using-default="props.usingDefault"
      @open-config="emit('open-config')"
    />
  </el-drawer>
</template>

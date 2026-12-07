<script setup lang="ts">
import AiChatPanel from '@/components/panels/AiChatPanel.vue'

const visible = defineModel<boolean>({ default: false })
const props = defineProps<{ modelName?: string }>()
const emit = defineEmits<{ 'open-config': [] }>()
</script>

<template>
  <el-drawer v-model="visible" size="420px" :with-header="false" class="ai-drawer">
    <AiChatPanel :model-name="props.modelName" @open-config="emit('open-config')" />
  </el-drawer>
</template>

<script setup lang="ts">
import BudgetPanel from '@/components/panels/BudgetPanel.vue'

const visible = defineModel<boolean>({ default: false })
</script>

<template>
  <el-dialog v-model="visible" title="设置本月生活费额度" width="min(620px, 94vw)">
    <BudgetPanel :active="visible" @close="visible = false" />
  </el-dialog>
</template>

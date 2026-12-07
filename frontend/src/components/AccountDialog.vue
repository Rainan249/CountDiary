<script setup lang="ts">
import AccountPanel from '@/components/panels/AccountPanel.vue'

const visible = defineModel<boolean>({ default: false })
</script>

<template>
  <el-dialog v-model="visible" title="账号与修改密码" width="min(440px, 94vw)">
    <AccountPanel :active="visible" @close="visible = false" />
  </el-dialog>
</template>

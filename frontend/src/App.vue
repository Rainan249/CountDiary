<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { setErrorNotifier, setUnauthorizedHandler } from '@/api'

const router = useRouter()

setErrorNotifier((message, code) => {
  if (code === 403) ElMessage.warning(message)
  else ElMessage.error(message)
})

setUnauthorizedHandler(() => {
  if (router.currentRoute.value.name !== 'login') {
    void router.push({ name: 'login' })
  }
})
</script>

<template>
  <RouterView />
</template>

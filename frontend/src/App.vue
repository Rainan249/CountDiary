<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { setErrorNotifier, setUnauthorizedHandler } from '@/api'
import { resetClientSession } from '@/utils/session'
import GlobalDialogMascots from '@/components/GlobalDialogMascots.vue'

const router = useRouter()

setErrorNotifier((message, code) => {
  if (code === 403) ElMessage.warning(message)
  else ElMessage.error(message)
})

setUnauthorizedHandler(() => {
  resetClientSession()
  if (router.currentRoute.value.name !== 'login') {
    void router.push({ name: 'login' })
  }
})
</script>

<template>
  <RouterView />
  <GlobalDialogMascots />
</template>

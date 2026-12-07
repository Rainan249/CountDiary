<script setup lang="ts">
import { useRouter } from 'vue-router'
import AccountPanel from '@/components/panels/AccountPanel.vue'

const router = useRouter()

function backToDashboard(): void {
  void router.push({ name: 'dashboard' })
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>个人中心</h1>
        <p>查看账号信息、成就徽章，并在此更新登录密码</p>
      </div>
    </header>

    <div class="card profile-card">
      <AccountPanel :active="true" @close="backToDashboard" />
    </div>
  </div>
</template>

<style scoped>
.profile-card {
  max-width: 620px;
  padding: 22px;
}
</style>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useLedgerStore } from '@/stores/ledger'
import BudgetPanel from '@/components/panels/BudgetPanel.vue'

const store = useLedgerStore()
const router = useRouter()

function backToDashboard(): void {
  void router.push({ name: 'dashboard' })
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>生活费额度</h1>
        <p>设置 {{ store.month }} 的生活费总额度，看板会据此计算执行率、日均可用与预警级别</p>
      </div>
    </header>

    <div class="card budget-card">
      <BudgetPanel :active="true" @close="backToDashboard" />
    </div>
  </div>
</template>

<style scoped>
.budget-card {
  max-width: 680px;
  padding: 22px;
}
</style>

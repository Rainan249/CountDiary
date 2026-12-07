<script setup lang="ts">
import { computed } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { monthLabel } from '@/utils/date'
import DiagnosisPanel from '@/components/panels/DiagnosisPanel.vue'

const store = useLedgerStore()
const title = computed(() => `月度消费诊断 · ${monthLabel(store.month)}`)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>{{ title }}</h1>
        <p>AI 基于本月账单、预算执行率、零消费天数与分类排行自动生成消费复盘报告</p>
      </div>
    </header>

    <div class="card diagnosis-card">
      <DiagnosisPanel :active="true" />
    </div>
  </div>
</template>

<style scoped>
.diagnosis-card {
  padding: 22px;
}
</style>

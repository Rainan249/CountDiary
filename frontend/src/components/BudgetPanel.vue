<script setup lang="ts">
import { computed, ref } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { ALERT_LABELS, ALERT_TAG_TYPES } from '@/utils/format'
import { chartPalette } from '@/utils/palette'
import BudgetDialog from './BudgetDialog.vue'
import MoneyText from './MoneyText.vue'

const store = useLedgerStore()
const dialogVisible = ref(false)

const budget = computed(() => store.budget)
const status = computed(() => budget.value?.alertLevel ?? 'NONE')
const percent = computed(() => Math.min(100, Math.max(0, budget.value?.usageRate ?? 0)))
const barColor = computed(() => {
  if (status.value === 'EXCEEDED') return chartPalette.accent
  if (status.value === 'WARNING') return chartPalette.amber
  return chartPalette.brand
})

function openDialog(): void {
  dialogVisible.value = true
}
</script>

<template>
  <div class="card budget-card">
    <div class="budget-main">
      <div class="budget-head">
        <span class="budget-label">本月生活费额度</span>
        <span class="budget-amount">
          <MoneyText v-if="budget?.hasBudget" :value="budget.budgetAmount" />
          <template v-else>未设置</template>
        </span>
        <el-tag :type="ALERT_TAG_TYPES[status]" effect="plain" size="small">
          {{ ALERT_LABELS[status] }}
        </el-tag>
      </div>

      <template v-if="budget?.hasBudget">
        <el-progress
          :percentage="percent"
          :stroke-width="8"
          :show-text="false"
          :color="barColor"
          class="budget-progress"
        />
        <div class="budget-meta">
          <span>已用 <MoneyText :value="budget.usedAmount" /></span>
          <span>{{ budget.usageRate.toFixed(2) }}%</span>
        </div>
      </template>
      <p v-else class="budget-meta">设置本月生活费额度后，按剩余天数计算每日可用。</p>
    </div>

    <div class="budget-side">
      <template v-if="budget?.hasBudget">
        <div class="budget-stat">
          <p class="stat-label">剩余</p>
          <p class="stat-value" :class="{ 'is-negative': (budget.remainingAmount ?? 0) < 0 }">
            <MoneyText :value="budget.remainingAmount" />
          </p>
        </div>
        <div class="budget-stat">
          <p class="stat-label">日均可用</p>
          <p class="stat-value"><MoneyText :value="budget.dailyAvailable" /></p>
        </div>
        <p :class="['budget-side-note', { 'is-warning': budget.remainingAmount < 0 }]">
          <template v-if="budget.remainingAmount < 0">
            已超支 <MoneyText :value="-budget.remainingAmount" />，建议收紧非必要开销。
          </template>
          <template v-else>
            今天起每天可花 <MoneyText :value="budget.dailyAvailable" />。
          </template>
        </p>
      </template>

      <el-button :type="budget?.hasBudget ? 'default' : 'primary'" class="budget-action" @click="openDialog">
        {{ budget?.hasBudget ? '调整额度' : '设置额度' }}
      </el-button>
    </div>

    <BudgetDialog v-model="dialogVisible" />
  </div>
</template>

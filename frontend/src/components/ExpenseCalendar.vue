<script setup lang="ts">
import { computed } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { monthStartWeekday, todayStr } from '@/utils/date'
import { formatMoney } from '@/utils/format'

const store = useLedgerStore()
const weekdayLabels = ['一', '二', '三', '四', '五', '六', '日']

const cells = computed(() => {
  const daily = store.heatmap?.dailyList ?? []
  const maxAmount = Math.max(...daily.map((item) => item.amount), 1)
  const blanks = Array.from({ length: monthStartWeekday(store.month) }, () => null)
  const today = todayStr()
  return [
    ...blanks,
    ...daily.map((item) => ({
      date: item.date,
      day: Number(item.date.slice(8, 10)),
      amount: item.amount,
      future: item.date > today,
      level: item.amount === 0 ? 0 : Math.max(1, Math.ceil((item.amount / maxAmount) * 4)),
    })),
  ]
})

const zeroDays = computed(() => store.heatmap?.zeroExpenseDays ?? 0)
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)

const cellTitle = (cell: { date: string; amount: number }): string =>
  `${cell.date} · ${cell.amount === 0 ? '零消费' : `¥${formatMoney(cell.amount)}`}`
</script>

<template>
  <div class="calendar">
    <div class="calendar-summary">
      <span>零消费 <strong>{{ zeroDays }}</strong> 天</span>
      <span class="muted">月支出 ¥{{ formatMoney(totalExpense) }}</span>
    </div>
    <div class="calendar-grid">
      <span v-for="label in weekdayLabels" :key="label" class="calendar-weekday">{{ label }}</span>
      <template v-for="(cell, index) in cells" :key="cell?.date ?? `blank-${index}`">
        <span v-if="!cell" class="calendar-cell is-blank" />
        <span
          v-else
          class="calendar-cell"
          :class="[`level-${cell.level}`, { 'is-future': cell.future, 'is-zero': cell.amount === 0 }]"
          :title="cellTitle(cell)"
        >
          {{ cell.day }}
        </span>
      </template>
    </div>
    <div class="calendar-legend">
      <span class="muted">消费强度</span>
      <span class="calendar-swatch level-0" />
      <span class="calendar-swatch level-1" />
      <span class="calendar-swatch level-2" />
      <span class="calendar-swatch level-3" />
      <span class="calendar-swatch level-4" />
    </div>
  </div>
</template>

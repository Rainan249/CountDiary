<script setup lang="ts">
import { computed } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { monthStartWeekday, todayStr } from '@/utils/date'
import { formatMoney } from '@/utils/format'
import MoneyText from './MoneyText.vue'

interface CalendarCell {
  date: string
  day: number
  amount: number
  future: boolean
  zero: boolean
  level: number
}

const store = useLedgerStore()
const weekdayLabels = ['一', '二', '三', '四', '五', '六', '日']
const emit = defineEmits<{ select: [date: string] }>()

const cells = computed(() => {
  const daily = store.heatmap?.dailyList ?? []
  if (!daily.length) return []
  const heatmapMonth = store.heatmap?.month ?? store.month
  const maxAmount = Math.max(...daily.map((item) => item.amount), 1)
  const blanks: null[] = Array.from({ length: monthStartWeekday(heatmapMonth) }, () => null)
  const today = todayStr()
  return [
    ...blanks,
    ...daily.map((item) => {
      const future = item.date > today
      return {
        date: item.date,
        day: Number(item.date.slice(8, 10)),
        amount: item.amount,
        future,
        zero: item.amount === 0 && !future,
        level: item.amount === 0 ? 0 : Math.max(1, Math.ceil((item.amount / maxAmount) * 4)),
      }
    }),
  ]
})

const zeroDays = computed(() => store.heatmap?.zeroExpenseDays ?? 0)
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)

function isClickable(cell: CalendarCell): boolean {
  return !cell.future
}

function amountLabel(cell: CalendarCell): string {
  if (cell.future) return '—'
  if (cell.amount === 0) return '¥0'
  if (cell.amount >= 100) return `¥${Math.round(cell.amount)}`
  return `¥${Number(cell.amount.toFixed(1))}`
}

function cellTitle(cell: CalendarCell): string {
  if (cell.future) return `${cell.date} · 尚未到来`
  if (cell.amount === 0) return `${cell.date} · 零消费打卡，点击查看当日账单`
  return `${cell.date} · ¥${formatMoney(cell.amount)}，点击预览当日账单`
}

function selectCell(cell: CalendarCell): void {
  if (isClickable(cell)) emit('select', cell.date)
}
</script>

<template>
  <div class="calendar">
    <div class="calendar-summary">
      <span>零消费 <strong>{{ zeroDays }}</strong> 天</span>
      <span class="muted">月支出 <MoneyText :value="totalExpense" /></span>
    </div>
    <div v-if="cells.length" class="calendar-grid">
      <span v-for="label in weekdayLabels" :key="label" class="calendar-weekday">{{ label }}</span>
      <template v-for="(cell, index) in cells" :key="cell?.date ?? `blank-${index}`">
        <span v-if="!cell" class="calendar-cell is-blank" />
        <span
          v-else
          class="calendar-cell"
          :class="[
            `level-${cell.level}`,
            {
              'is-future': cell.future,
              'is-zero': cell.zero,
              'is-clickable': isClickable(cell),
            },
          ]"
          :title="cellTitle(cell)"
          :role="isClickable(cell) ? 'button' : undefined"
          :tabindex="isClickable(cell) ? 0 : undefined"
          @click="selectCell(cell)"
          @keydown.enter="selectCell(cell)"
        >
          <span class="calendar-day">{{ cell.day }}</span>
          <span class="calendar-amount">{{ amountLabel(cell) }}</span>
        </span>
      </template>
    </div>
    <div v-else class="calendar-empty">暂无数据</div>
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

<style scoped>
.calendar-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 1;
  min-height: 160px;
  font-size: 12.5px;
  color: var(--muted);
}
</style>

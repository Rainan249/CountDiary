<script setup lang="ts">
import { computed, ref } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { monthLabel, monthRange } from '@/utils/date'
import TrendChart from '@/components/TrendChart.vue'
import CategoryDonut from '@/components/CategoryDonut.vue'
import MonthlyBars from '@/components/MonthlyBars.vue'
import ExpenseCalendar from '@/components/ExpenseCalendar.vue'
import BudgetPanel from '@/components/BudgetPanel.vue'
import CategoryDetailDrawer from '@/components/CategoryDetailDrawer.vue'
import RecordPreviewDialog from '@/components/RecordPreviewDialog.vue'
import DiagnosisDialog from '@/components/DiagnosisDialog.vue'

interface PreviewFilter {
  startDate: string
  endDate: string
  categoryId?: number
  type?: 1 | 2
}

const store = useLedgerStore()
const diagnosisOpen = ref(false)
const categoryOpen = ref(false)
const previewOpen = ref(false)
const previewTitle = ref('')
const previewFilters = ref<PreviewFilter>({ ...monthRange(store.month) })

const nickname = computed(() => store.me?.nickname ?? '同学')
const zeroDays = computed(() => store.heatmap?.zeroExpenseDays ?? 0)

function showPreview(title: string, filters: PreviewFilter): void {
  previewTitle.value = title
  previewFilters.value = filters
  previewOpen.value = true
}

function openMonthPreview(month: string): void {
  showPreview(`${monthLabel(month)}账单`, { ...monthRange(month) })
}

function openCategoryPreview(categoryId: number): void {
  const categoryName =
    store.expenseCategories.find((item) => item.id === categoryId)?.name ??
    store.ranking.find((item) => item.categoryId === categoryId)?.categoryName ??
    '分类'
  showPreview(`${categoryName} · ${monthLabel(store.month)}`, {
    ...monthRange(store.month),
    categoryId,
    type: 1,
  })
}

function openDatePreview(date: string): void {
  showPreview(`${date} 消费明细`, {
    startDate: date,
    endDate: date,
    type: 1,
  })
}

const kpis = computed(() => {
  const balance = store.overview?.balance ?? 0
  return [
    {
      key: 'balance',
      label: '剩余结余',
      value: `¥${formatMoney(balance)}`,
      hint: balance >= 0 ? '收支为正，继续保持' : '支出已超过收入',
      icon: 'brand',
    },
    {
      key: 'expense',
      label: '本月支出',
      value: `¥${formatMoney(store.overview?.totalExpense)}`,
      hint: `${store.overview?.expenseCount ?? 0} 笔消费`,
      icon: 'danger',
    },
    {
      key: 'income',
      label: '本月收入',
      value: `¥${formatMoney(store.overview?.totalIncome)}`,
      hint: `${store.overview?.incomeCount ?? 0} 笔入账`,
      icon: 'success',
    },
    {
      key: 'zero',
      label: '零消费天数',
      value: `${zeroDays.value} 天`,
      hint: '本月没有支出的日子',
      icon: 'warning',
    },
  ]
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>你好，{{ nickname }}</h1>
        <p>
          {{ monthLabel(store.month) }} · 本月 {{ store.overview?.expenseCount ?? 0 }} 笔消费，{{ zeroDays }} 个零消费日
        </p>
      </div>
      <div class="page-actions">
        <el-button @click="diagnosisOpen = true">月度诊断</el-button>
      </div>
    </header>

    <section class="kpi-grid">
      <article v-for="kpi in kpis" :key="kpi.key" class="card kpi-card">
        <p class="kpi-label">{{ kpi.label }}</p>
        <p class="kpi-value">{{ kpi.value }}</p>
        <p class="kpi-hint">{{ kpi.hint }}</p>
        <span :class="['kpi-icon', `is-${kpi.icon}`]" aria-hidden="true">
          <svg
            v-if="kpi.key === 'balance'"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M3.5 7.5A2.5 2.5 0 0 1 6 5h11a2 2 0 0 1 2 2v1" />
            <rect x="3.5" y="7.5" width="17" height="12" rx="2.5" />
            <path d="M16 13.5h1.5" />
          </svg>
          <svg
            v-else-if="kpi.key === 'expense'"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 19V5M6.5 10.5 12 5l5.5 5.5" />
          </svg>
          <svg
            v-else-if="kpi.key === 'income'"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 5v14M17.5 13.5 12 19l-5.5-5.5" />
          </svg>
          <svg
            v-else
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <rect x="3.5" y="5" width="17" height="15" rx="2.5" />
            <path d="M8 3.5v3M16 3.5v3M3.5 10h17" />
            <path d="m9 15 2 2 4-4" />
          </svg>
        </span>
      </article>
    </section>

    <BudgetPanel />

    <section class="chart-grid">
      <article class="card chart-card">
        <header class="chart-card-head">
          <div>
            <h2>每日支出趋势</h2>
            <p>{{ monthLabel(store.month) }}，按实际消费日期统计</p>
          </div>
        </header>
        <div class="chart-body">
          <TrendChart />
        </div>
      </article>

      <article class="card chart-card">
        <header class="chart-card-head">
          <div>
            <h2>分类消耗</h2>
            <p>本月支出结构 Top 4 · 点击预览分类账单</p>
          </div>
          <button
            type="button"
            class="chart-badge is-clickable"
            title="查看全部分类消耗"
            @click="categoryOpen = true"
          >
            {{ store.expenseCategories.length }} 类
          </button>
        </header>
        <div class="chart-body">
          <CategoryDonut @select="openCategoryPreview" />
        </div>
      </article>

      <article class="card chart-card">
        <header class="chart-card-head">
          <div>
            <h2>近 6 个月收支</h2>
            <p>点击月份柱子预览当月账单</p>
          </div>
        </header>
        <div class="chart-body">
          <MonthlyBars @select="openMonthPreview" />
        </div>
      </article>

      <article class="card chart-card">
        <header class="chart-card-head">
          <div>
            <h2>消费日历</h2>
            <p>日期下方直接显示当天支出，点击预览当日账单</p>
          </div>
        </header>
        <div class="chart-body">
          <ExpenseCalendar @select="openDatePreview" />
        </div>
      </article>
    </section>

    <CategoryDetailDrawer v-model="categoryOpen" />
    <RecordPreviewDialog
      v-model="previewOpen"
      :title="previewTitle"
      :filter-params="previewFilters"
    />
    <DiagnosisDialog v-model="diagnosisOpen" />
  </div>
</template>

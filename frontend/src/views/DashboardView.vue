<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { vaultApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { monthLabel, monthRange } from '@/utils/date'
import TrendChart from '@/components/TrendChart.vue'
import CategoryDonut from '@/components/CategoryDonut.vue'
import MonthlyBars from '@/components/MonthlyBars.vue'
import ExpenseCalendar from '@/components/ExpenseCalendar.vue'
import MoneyText from '@/components/MoneyText.vue'
import BudgetPanel from '@/components/BudgetPanel.vue'
import CategoryDetailDrawer from '@/components/CategoryDetailDrawer.vue'
import RecordPreviewDialog from '@/components/RecordPreviewDialog.vue'
import DiagnosisDialog from '@/components/DiagnosisDialog.vue'
import VaultDialog from '@/components/VaultDialog.vue'

interface PreviewFilter {
  startDate: string
  endDate: string
  categoryId?: number
}

const store = useLedgerStore()
const diagnosisOpen = ref(false)
const categoryOpen = ref(false)
const previewOpen = ref(false)
const vaultOpen = ref(false)
const transferring = ref(false)
const previewTitle = ref('')
const previewFilters = ref<PreviewFilter>({ ...monthRange(store.month) })

const nickname = computed(() => store.me?.nickname ?? '同学')
const zeroDays = computed(() => store.overview?.zeroExpenseDays ?? store.heatmap?.zeroExpenseDays ?? 0)
const vaultBalance = computed(() => store.vault?.totalBalance ?? 0)
const vaultGoal = computed(() => store.vault?.goalAmount ?? 0)
const vaultProgress = computed(() => Math.min(100, Math.max(0, store.vault?.progressRate ?? 0)))
const lastMonthSurplus = computed(() => store.vault?.lastMonthSurplus ?? 0)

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
  })
}

function openDatePreview(date: string): void {
  showPreview(`${date} 消费明细`, {
    startDate: date,
    endDate: date,
  })
}

async function transferLastMonthSurplus(): Promise<void> {
  const month = store.vault?.lastMonth
  if (!month || transferring.value) return
  transferring.value = true
  try {
    const result = await vaultApi.transferSurplus({ month })
    ElMessage.success(`已将 ¥${formatMoney(result.amount)} 上月结余转入小金库`)
    await store.refreshDashboard()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    transferring.value = false
  }
}

const remaining = computed(() => store.overview?.remainingBudget ?? 0)
const hasBudget = computed(() => store.overview?.hasBudget ?? false)
const budgetAmount = computed(() => store.overview?.budgetAmount ?? 0)
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)
const expenseCount = computed(() => store.overview?.expenseCount ?? 0)
const dailyAvailable = computed(() => store.budget?.dailyAvailable ?? 0)
const budgetUsedPercent = computed(() => {
  if (!hasBudget.value || budgetAmount.value <= 0) return 0
  return Math.min(100, Math.max(0, (totalExpense.value / budgetAmount.value) * 100))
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
      <article class="kpi-hero">
        <div class="hero-head">
          <p class="hero-label">剩余生活费</p>
          <span class="hero-period">{{ monthLabel(store.month) }}</span>
        </div>
        <p class="hero-value" :class="{ 'is-negative': remaining < 0 }">
          <MoneyText :value="remaining" />
        </p>
        <p class="hero-hint">
          <template v-if="hasBudget">
            生活费额度 <MoneyText :value="budgetAmount" /> ·
            {{ remaining < 0 ? '已超支' : '还可支配' }}
          </template>
          <template v-else>还未设置本月生活费额度</template>
        </p>
        <div v-if="hasBudget" class="hero-meter" :class="{ 'is-negative': remaining < 0 }">
          <div class="hero-meter-head">
            <span>预算已用 {{ budgetUsedPercent.toFixed(1) }}%</span>
            <span>日均可用 <MoneyText :value="dailyAvailable" /></span>
          </div>
          <div class="hero-meter-track">
            <span :style="{ width: `${budgetUsedPercent}%` }"></span>
          </div>
        </div>
        <p v-else class="hero-empty">设置本月生活费额度后，这里会显示预算消耗进度。</p>
      </article>

      <article class="card kpi-card kpi-stat">
        <p class="kpi-label">本月已支出</p>
        <p class="kpi-value"><MoneyText :value="totalExpense" /></p>
        <p class="kpi-hint">{{ expenseCount }} 笔消费</p>
        <span class="kpi-icon is-danger" aria-hidden="true">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 19V5M6.5 10.5 12 5l5.5 5.5" />
          </svg>
        </span>
      </article>

      <article class="card kpi-card kpi-stat">
        <p class="kpi-label">零消费天数</p>
        <p class="kpi-value">{{ zeroDays }}<span class="kpi-unit">天</span></p>
        <p class="kpi-hint">本月没有消费的日子</p>
        <span class="kpi-icon is-warning" aria-hidden="true">
          <svg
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

      <article class="card kpi-card kpi-vault" @click="vaultOpen = true">
        <div class="vault-main">
          <p class="kpi-label">我的小金库</p>
          <p class="vault-value"><MoneyText :value="vaultBalance" /></p>
          <p class="kpi-hint">点击查看攒钱明细与心愿进度</p>
        </div>
        <div class="vault-mid">
          <div class="vault-goal-line">
            <span>心愿目标 <MoneyText :value="vaultGoal" /></span>
            <span>{{ vaultProgress.toFixed(2) }}%</span>
          </div>
          <el-progress
            :percentage="vaultProgress"
            :stroke-width="6"
            :show-text="false"
            color="var(--vault)"
            class="vault-kpi-progress"
          />
        </div>
        <div class="vault-actions">
          <button type="button" class="vault-quick" @click.stop="vaultOpen = true">+ 攒一笔</button>
          <button
            v-if="lastMonthSurplus > 0"
            type="button"
            class="vault-transfer-tag"
            :disabled="transferring"
            @click.stop="transferLastMonthSurplus"
          >
            转入上月结余 <MoneyText :value="lastMonthSurplus" />
          </button>
        </div>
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
            <h2>近 6 个月生活费 vs 支出</h2>
            <p>对比每月生活费额度与实际支出，点击月份柱子预览账单</p>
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
    <VaultDialog v-model="vaultOpen" />
    <RecordPreviewDialog
      v-model="previewOpen"
      :title="previewTitle"
      :filter-params="previewFilters"
    />
    <DiagnosisDialog v-model="diagnosisOpen" />
  </div>
</template>

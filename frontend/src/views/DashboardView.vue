<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { vaultApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney, ALERT_LABELS } from '@/utils/format'
import { monthLabel, monthRange } from '@/utils/date'
import { greetingForHour } from '@/utils/greeting'
import TrendChart from '@/components/TrendChart.vue'
import CategoryDonut from '@/components/CategoryDonut.vue'
import MonthlyBars from '@/components/MonthlyBars.vue'
import ExpenseCalendar from '@/components/ExpenseCalendar.vue'
import MoneyText from '@/components/MoneyText.vue'
import BudgetDialog from '@/components/BudgetDialog.vue'
import CategoryDetailDrawer from '@/components/CategoryDetailDrawer.vue'
import RecordPreviewDialog from '@/components/RecordPreviewDialog.vue'
import VaultDialog from '@/components/VaultDialog.vue'

interface PreviewFilter {
  startDate: string
  endDate: string
  categoryId?: number
}

const store = useLedgerStore()
const categoryOpen = ref(false)
const previewOpen = ref(false)
const vaultOpen = ref(false)
const budgetOpen = ref(false)
const transferring = ref(false)
const previewTitle = ref('')
const previewFilters = ref<PreviewFilter>({ ...monthRange(store.month) })

const nickname = computed(() => store.me?.nickname ?? '同学')
const currentHour = ref(new Date().getHours())
const greeting = computed(() => greetingForHour(currentHour.value, nickname.value))
let hourTimer: ReturnType<typeof setInterval> | undefined

onMounted(() => {
  hourTimer = setInterval(() => {
    currentHour.value = new Date().getHours()
  }, 60_000)
})

onBeforeUnmount(() => {
  if (hourTimer !== undefined) clearInterval(hourTimer)
})

const eyebrowPeriod = computed(() => {
  const [year, month] = store.month.split('-')
  return `${year}年${Number(month)}月`
})
const zeroDays = computed(() => store.overview?.zeroExpenseDays ?? store.heatmap?.zeroExpenseDays ?? 0)
const vaultBalance = computed(() => store.vault?.totalBalance ?? 0)
const vaultGoal = computed(() => store.vault?.goalAmount ?? 0)
const vaultProgressRate = computed(() => store.vault?.progressRate ?? 0)
const vaultProgress = computed(() => Math.min(100, Math.max(0, vaultProgressRate.value)))
const lastMonthSurplus = computed(() => store.vault?.lastMonthSurplus ?? 0)
const vaultGoalCount = computed(() => store.vault?.goals?.length ?? 0)
const defaultVaultGoalId = computed(
  () => store.vault?.goals?.find((goal) => goal.status === 1)?.id,
)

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
  const goalId = defaultVaultGoalId.value
  if (!month || goalId === undefined || transferring.value) return
  transferring.value = true
  try {
    const result = await vaultApi.transferSurplus({ month, goalId })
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
const budgetStatus = computed(() => store.budget?.alertLevel ?? 'NONE')
const budgetUsedPercent = computed(() => {
  if (!hasBudget.value) return 0
  return store.budget?.usageRate ?? 0
})
const budgetBarPercent = computed(() => Math.min(100, Math.max(0, budgetUsedPercent.value)))
const financeStatus = computed(() => {
  if (!hasBudget.value) return { label: '待设额度', tone: 'muted' }
  if (remaining.value < 0 || budgetUsedPercent.value > 100) {
    return { label: '预算已超支', tone: 'danger' }
  }
  if (budgetUsedPercent.value >= 80) return { label: '额度偏紧', tone: 'warning' }
  return { label: '额度充裕', tone: 'normal' }
})
const budgetTone = computed(() => {
  if (!hasBudget.value) return 'muted'
  if (budgetUsedPercent.value > 100) return 'danger'
  if (budgetUsedPercent.value >= 80) return 'warning'
  return 'normal'
})

const achievements = computed(() => store.achievements)
const streakDays = computed(() => achievements.value?.streakDays ?? 0)
const activeDays = computed(() => achievements.value?.activeDays ?? 0)
const totalRecords = computed(() => achievements.value?.totalRecords ?? 0)
const unlockedBadgeCount = computed(
  () => achievements.value?.badges.filter((badge) => badge.unlocked).length ?? 0,
)

function badgeProgressText(badge: { progress: number; target: number; unit: string; unlocked: boolean }): string {
  if (badge.unlocked) return '已解锁'
  if (badge.unit === '元') {
    return `${formatMoney(badge.progress)} / ${formatMoney(badge.target)} 元`
  }
  return `${Math.round(badge.progress)} / ${Math.round(badge.target)} ${badge.unit}`
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div class="hero-welcome">
        <p class="hero-eyebrow">
          <span class="eyebrow-dot" aria-hidden="true"></span>
          WEALTH &amp; LEDGER · {{ eyebrowPeriod }}
        </p>
        <h1>{{ greeting }}</h1>
        <div class="hero-summary">
          <span class="summary-pill">
            本月 <strong>{{ store.overview?.expenseCount ?? 0 }}</strong> 笔消费
            <span class="pill-sep" aria-hidden="true">·</span>
            <strong>{{ zeroDays }}</strong> 个零消费日
          </span>
        </div>
      </div>

      <div class="hero-ai">
        <div class="ai-entry-bar">
          <span class="finance-state" :class="`is-${financeStatus.tone}`">
            <span class="finance-dot" aria-hidden="true"></span>
            {{ financeStatus.label }}
          </span>
          <span class="ai-entry-divider" aria-hidden="true"></span>
          <button type="button" class="ai-entry-trigger" @click="store.openAiDrawer()">
            <span class="ai-entry-placeholder">“跟 AI 说一句，如：午饭 18 元...”</span>
            <span class="ai-entry-arrow" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M5 12h13M13 6.5 18.5 12 13 17.5" />
              </svg>
            </span>
          </button>
        </div>
      </div>
    </header>

    <section class="kpi-grid">
      <article class="kpi-hero">
        <div class="hero-head">
          <div class="hero-heading">
            <p class="hero-label">剩余生活费</p>
            <span
              v-if="hasBudget"
              class="hero-status"
              :class="`is-${budgetTone}`"
            >
              {{ ALERT_LABELS[budgetStatus] }}
            </span>
          </div>
          <div class="hero-head-actions">
            <span class="hero-period">{{ monthLabel(store.month) }}</span>
            <button type="button" class="hero-adjust" @click.stop="budgetOpen = true">
              {{ hasBudget ? '调整额度' : '设置额度' }}
            </button>
          </div>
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
        <div v-if="hasBudget" class="hero-meter" :class="`is-${budgetTone}`">
          <div class="hero-meter-head">
            <span class="hero-meter-usage">预算已用 {{ budgetUsedPercent.toFixed(1) }}%</span>
            <span v-if="budgetUsedPercent > 100" class="hero-meter-over">
              已超支 <MoneyText :value="Math.abs(remaining)" />
            </span>
            <span v-else>日均可用 <MoneyText :value="dailyAvailable" /></span>
          </div>
          <div class="hero-meter-track">
            <span :style="{ width: `${budgetBarPercent}%` }"></span>
          </div>
        </div>
        <p v-else class="hero-empty">设置本月生活费额度后，这里会显示预算消耗进度。</p>
      </article>

      <article class="card kpi-card kpi-stat">
        <p class="kpi-label">本月已支出</p>
        <p class="kpi-value"><MoneyText :value="totalExpense" /></p>
        <p class="kpi-hint">{{ expenseCount }} 笔消费</p>
        <span class="kpi-icon is-sand" aria-hidden="true">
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
          <p class="kpi-hint">共 {{ vaultGoalCount }} 个目标 · 点击查看攒钱明细</p>
        </div>
        <div class="vault-mid">
          <div class="vault-goal-line">
            <span>合计目标 <MoneyText :value="vaultGoal" /></span>
            <span>{{ vaultProgressRate.toFixed(2) }}%</span>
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
            v-if="lastMonthSurplus > 0 && defaultVaultGoalId !== undefined"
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

    <section v-if="achievements" class="card achievement-card">
      <div class="achievement-summary">
        <span class="achievement-flame" aria-hidden="true">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 3c1.8 3.2 4.8 4.6 4.8 8.2A4.8 4.8 0 0 1 12 16a4.8 4.8 0 0 1-4.8-4.8C7.2 8.7 9.3 6.9 12 3Z" />
            <path d="M12 21c2.2 0 4-1.5 4-3.5S14.8 14 12 14s-4 1.5-4 3.5S9.8 21 12 21Z" />
          </svg>
        </span>
        <div class="achievement-summary-copy">
          <p class="kpi-label">连续记账打卡</p>
          <p class="achievement-streak">
            <strong>{{ streakDays }}</strong><span>天</span>
          </p>
          <p class="kpi-hint">
            累计活跃 {{ activeDays }} 天 · 共 {{ totalRecords }} 笔记账 · 已解锁
            {{ unlockedBadgeCount }} / {{ achievements.badges.length }} 枚徽章
          </p>
        </div>
      </div>
      <div class="achievement-badges">
        <article
          v-for="badge in achievements.badges"
          :key="badge.code"
          class="achievement-badge"
          :class="{ 'is-unlocked': badge.unlocked }"
        >
          <span class="achievement-badge-mark" aria-hidden="true">
            {{ badge.unlocked ? '★' : '☆' }}
          </span>
          <div class="achievement-badge-copy">
            <strong>{{ badge.name }}</strong>
            <p>{{ badge.description }}</p>
            <span class="achievement-badge-progress">{{ badgeProgressText(badge) }}</span>
          </div>
        </article>
      </div>
    </section>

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
    <BudgetDialog v-model="budgetOpen" />
    <RecordPreviewDialog
      v-model="previewOpen"
      :title="previewTitle"
      :filter-params="previewFilters"
    />
  </div>
</template>

<style scoped>
.page-head {
  position: relative;
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 24px;
  flex-wrap: wrap;
  margin-bottom: 24px;
  background: radial-gradient(circle at 12% 20%, rgba(212, 175, 55, 0.08), transparent 45%);
}

.hero-welcome {
  min-width: 0;
}

.hero-eyebrow {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 0 8px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  color: #9a6f26;
  text-transform: uppercase;
  white-space: nowrap;
}

.eyebrow-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #c8a96b;
}

.page-head h1 {
  margin: 0;
  font-family: var(--font-display);
  font-size: clamp(28px, 3vw, 38px);
  line-height: 1.2;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: #181613;
}

.hero-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.summary-pill {
  display: inline-flex;
  align-items: center;
  padding: 4px 12px;
  border: 1px solid rgba(200, 169, 107, 0.25);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.75);
  font-size: 13px;
  line-height: 1.6;
  color: #78716c;
}

.summary-pill strong {
  margin: 0 2px;
  color: #9a6f26;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.pill-sep {
  margin: 0 4px;
  color: rgba(200, 169, 107, 0.7);
}

.hero-ai {
  width: 380px;
  max-width: 100%;
  display: flex;
  justify-content: flex-end;
}

.ai-entry-bar {
  width: 100%;
  max-width: 380px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 6px 6px 13px;
  background: #ffffff;
  border: 1px solid rgba(200, 169, 107, 0.28);
  border-radius: 999px;
  box-shadow:
    0 1px 0 rgba(255, 255, 255, 0.9) inset,
    0 16px 32px -28px rgba(22, 18, 12, 0.38);
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.ai-entry-bar:hover {
  border-color: rgba(200, 169, 107, 0.5);
  box-shadow:
    0 1px 0 rgba(255, 255, 255, 0.9) inset,
    0 18px 36px -26px rgba(200, 169, 107, 0.35);
}

.finance-state {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.01em;
  color: #6f5a33;
  white-space: nowrap;
}

.finance-state.is-danger {
  color: #a65b3b;
}

.finance-state.is-warning {
  color: #8c672c;
}

.finance-state.is-muted {
  color: #8a8172;
}

.finance-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #c8a96b;
  box-shadow: 0 0 0 3px rgba(200, 169, 107, 0.13);
}

.ai-entry-divider {
  width: 1px;
  height: 16px;
  flex-shrink: 0;
  background: rgba(200, 169, 107, 0.24);
}

.ai-entry-trigger {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 0 0 2px;
  border: 0;
  background: transparent;
  color: inherit;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.ai-entry-placeholder {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11.5px;
  color: #998f80;
}

.ai-entry-arrow {
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(212, 175, 55, 0.35);
  border-radius: 50%;
  background: linear-gradient(135deg, #26211a, #14110c);
  color: #e9d3a0;
  box-shadow: 0 4px 10px -6px rgba(18, 14, 9, 0.65);
  transition: transform 0.18s ease, background 0.18s ease, color 0.18s ease;
}

.ai-entry-trigger:hover .ai-entry-arrow {
  transform: translateX(1px);
  background: linear-gradient(135deg, #b8860b, #8c672c);
  color: #1a1408;
}

.ai-entry-arrow svg {
  width: 13px;
  height: 13px;
}

.hero-status.is-warning {
  border-color: rgba(224, 168, 74, 0.55);
  background: rgba(224, 168, 74, 0.16);
  color: #f0c27a;
}

.hero-status.is-normal {
  border-color: rgba(212, 175, 55, 0.42);
  background: linear-gradient(135deg, rgba(200, 169, 107, 0.24), rgba(212, 175, 55, 0.08));
  color: #e9d3a0;
}

.hero-meter.is-warning .hero-meter-usage {
  color: #f0c27a;
  font-weight: 600;
}

.hero-meter.is-danger .hero-meter-usage,
.hero-meter-over {
  color: #efb09a;
  font-weight: 600;
}

.hero-meter.is-warning .hero-meter-track span {
  background: linear-gradient(90deg, #c98c2e 0%, #f0c27a 100%);
}

.hero-meter.is-danger .hero-meter-track span {
  background: linear-gradient(90deg, #a8453a 0%, #e08a6f 100%);
}

.achievement-card {
  display: grid;
  grid-template-columns: minmax(190px, 0.9fr) minmax(0, 2.6fr);
  align-items: center;
  gap: 24px;
  margin-top: 14px;
  padding: 18px 22px;
  background:
    radial-gradient(circle at 0% 50%, rgba(212, 175, 55, 0.09), transparent 42%),
    linear-gradient(180deg, #ffffff 0%, #fffdf8 100%);
}

.achievement-summary {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.achievement-flame {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(200, 169, 107, 0.32);
  border-radius: 13px;
  background: linear-gradient(135deg, #fffaf0, #fdf1da);
  color: #c47a3a;
}

.achievement-flame svg {
  width: 23px;
  height: 23px;
}

.achievement-summary-copy {
  min-width: 0;
}

.achievement-streak {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin: 3px 0 2px;
  font-family: var(--font-display);
  line-height: 1;
  color: var(--ink);
}

.achievement-streak strong {
  font-size: 34px;
  font-weight: 700;
  letter-spacing: -0.03em;
  font-variant-numeric: tabular-nums;
}

.achievement-streak span {
  font-size: 13px;
  font-weight: 500;
  color: var(--muted);
}

.achievement-badges {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 9px;
  min-width: 0;
}

.achievement-badge {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  min-width: 0;
  padding: 9px 10px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  background: #fcfbf8;
  opacity: 0.58;
  transition: border-color 0.2s ease, background 0.2s ease, opacity 0.2s ease;
}

.achievement-badge.is-unlocked {
  border-style: solid;
  border-color: rgba(200, 169, 107, 0.45);
  background: linear-gradient(140deg, #fffaf0, #fdf4e3);
  opacity: 1;
}

.achievement-badge-mark {
  flex-shrink: 0;
  font-size: 13px;
  line-height: 1.35;
  color: #c3ae88;
}

.achievement-badge.is-unlocked .achievement-badge-mark {
  color: #c47a3a;
}

.achievement-badge-copy {
  min-width: 0;
}

.achievement-badge-copy strong {
  display: block;
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-soft);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.achievement-badge-copy p {
  margin-top: 2px;
  overflow: hidden;
  font-size: 10.5px;
  line-height: 1.45;
  color: var(--muted-soft);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.achievement-badge-progress {
  display: block;
  margin-top: 4px;
  font-size: 10.5px;
  font-variant-numeric: tabular-nums;
  color: #9a6f26;
}

@media (max-width: 1120px) {
  .achievement-card {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .achievement-badges {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .achievement-badges {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 420px) {
  .achievement-badges {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .page-head {
    align-items: flex-start;
    gap: 16px;
  }

  .hero-ai {
    width: 100%;
  }

  .ai-entry-bar {
    max-width: none;
  }
}
</style>

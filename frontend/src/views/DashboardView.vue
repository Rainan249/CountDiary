<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi, analyticsApi, recordApi, templateApi, vaultApi } from '@/api'
import type { MonthlyInsights, RecordItem, RecurringTemplate } from '@/types'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney, ALERT_LABELS } from '@/utils/format'
import { currentMonth, monthLabel, monthRange } from '@/utils/date'
import { getToken } from '@/utils/token'
import { greetingForHour } from '@/utils/greeting'
import TrendChart from '@/components/TrendChart.vue'
import CategoryDonut from '@/components/CategoryDonut.vue'
import MonthlyBars from '@/components/MonthlyBars.vue'
import ExpenseCalendar from '@/components/ExpenseCalendar.vue'
import MoneyText from '@/components/MoneyText.vue'
import BudgetDialog from '@/components/BudgetDialog.vue'
import CategoryDetailDrawer from '@/components/CategoryDetailDrawer.vue'
import ReceiptCard from '@/components/ReceiptCard.vue'
import RecordPreviewDialog from '@/components/RecordPreviewDialog.vue'
import VaultDialog from '@/components/VaultDialog.vue'

interface PreviewFilter {
  startDate: string
  endDate: string
  categoryId?: number
  excludeCategoryIds?: number[]
}

const store = useLedgerStore()
const categoryOpen = ref(false)
const previewOpen = ref(false)
const vaultOpen = ref(false)
const budgetOpen = ref(false)
const transferring = ref(false)
const previewTitle = ref('')
const previewFilters = ref<PreviewFilter>({ ...monthRange(store.month) })

const insights = ref<MonthlyInsights | null>(null)
const quickText = ref('')
const quickLoading = ref(false)
const lastQuickRecord = ref<RecordItem | null>(null)
const dueTemplates = ref<RecurringTemplate[]>([])
const triggeringTemplateId = ref<number | null>(null)

const QUICK_EXAMPLES = [
  '中午二食堂麻辣烫花了 18.5 元',
  '瑞幸生椰拿铁 16 犒劳一下',
  '晚上和室友拼单烧烤花了 46.5',
  '买专业课教材和打印 42 元',
  '昨天打车回宿舍 14.2 元',
]
const typedPlaceholder = ref('试试输入：' + QUICK_EXAMPLES[0])
let exampleIndex = 0
let charIndex = QUICK_EXAMPLES[0]!.length
let deleting = false
let typeTimer: ReturnType<typeof setTimeout> | undefined

function stepTypewriter(): void {
  const current = QUICK_EXAMPLES[exampleIndex] ?? QUICK_EXAMPLES[0]!
  if (!deleting) {
    if (charIndex < current.length) {
      charIndex++
      typedPlaceholder.value = '试试输入：' + current.slice(0, charIndex)
      typeTimer = setTimeout(stepTypewriter, 55)
    } else {
      deleting = true
      typeTimer = setTimeout(stepTypewriter, 2200)
    }
  } else if (charIndex > 0) {
    charIndex--
    typedPlaceholder.value = '试试输入：' + current.slice(0, charIndex)
    typeTimer = setTimeout(stepTypewriter, 28)
  } else {
    deleting = false
    exampleIndex = (exampleIndex + 1) % QUICK_EXAMPLES.length
    typeTimer = setTimeout(stepTypewriter, 260)
  }
}

async function loadInsights(): Promise<void> {
  if (!getToken()) return
  try {
    insights.value = await analyticsApi.insights(store.month)
  } catch {
    insights.value = null
  }
}

async function submitQuickRecord(): Promise<void> {
  const text = quickText.value.trim()
  if (!text || quickLoading.value) return
  quickLoading.value = true
  try {
    const saved = await aiApi.quickRecord(text)
    lastQuickRecord.value = saved
    quickText.value = ''
    ElMessage.success(`已记账：${saved.categoryName} -¥${formatMoney(saved.amount)}`)
    await Promise.all([store.refreshAll(), loadInsights()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    quickLoading.value = false
  }
}

async function loadDueTemplates(): Promise<void> {
  if (!getToken() || store.month !== currentMonth()) {
    dueTemplates.value = []
    return
  }
  try {
    const list = await templateApi.list()
    const todayDate = new Date().getDate()
    dueTemplates.value = list
      .filter((t) => t.lastGeneratedMonth !== store.month && t.billingDay <= todayDate + 3)
      .sort((a, b) => a.billingDay - b.billingDay)
  } catch {
    dueTemplates.value = []
  }
}

function dueBadgeText(billingDay: number): { label: string; tone: 'overdue' | 'today' | 'soon' } {
  const diff = billingDay - new Date().getDate()
  if (diff < 0) return { label: `已过扣款日 ${Math.abs(diff)} 天`, tone: 'overdue' }
  if (diff === 0) return { label: '今日到期', tone: 'today' }
  return { label: `${diff} 天后到期`, tone: 'soon' }
}

async function confirmDueTemplate(tpl: RecurringTemplate): Promise<void> {
  if (triggeringTemplateId.value !== null) return
  triggeringTemplateId.value = tpl.id
  try {
    const res = await templateApi.trigger(tpl.id)
    dueTemplates.value = dueTemplates.value.filter((item) => item.id !== tpl.id)
    const todayIso = new Date().toISOString().slice(0, 10)
    let matched: RecordItem | undefined
    try {
      const page = await recordApi.list({ page: 1, size: 5 })
      matched = page.list.find((r) => r.id === res.recordId) ?? page.list[0]
    } catch {
      matched = undefined
    }
    lastQuickRecord.value = matched ?? {
      id: res.recordId,
      categoryId: tpl.categoryId,
      categoryName: tpl.categoryName,
      categoryIcon: '',
      categoryColor: tpl.categoryColor,
      type: 1,
      amount: tpl.amount,
      recordDate: todayIso,
      remark: tpl.remark ?? tpl.title,
      source: 1,
      createdAt: new Date().toISOString(),
    }
    ElMessage.success(`已入账：${tpl.title} -¥${formatMoney(tpl.amount)}`)
    await Promise.all([store.refreshAll(), loadInsights()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    triggeringTemplateId.value = null
  }
}

watch(
  () => [store.month, store.overview?.expenseCount, store.overview?.totalExpense],
  () => {
    if (!getToken()) return
    void loadInsights()
    void loadDueTemplates()
  },
  { immediate: true },
)

const nickname = computed(() => store.me?.nickname ?? '同学')
const currentHour = ref(new Date().getHours())
const greeting = computed(() => greetingForHour(currentHour.value, nickname.value))
let hourTimer: ReturnType<typeof setInterval> | undefined

onMounted(() => {
  hourTimer = setInterval(() => {
    currentHour.value = new Date().getHours()
  }, 60_000)
  const reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  if (!reducedMotion) {
    typeTimer = setTimeout(stepTypewriter, 2200)
  }
})

onBeforeUnmount(() => {
  if (hourTimer !== undefined) clearInterval(hourTimer)
  if (typeTimer !== undefined) clearTimeout(typeTimer)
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

function openCategoryPreview(categoryId: number | null): void {
  if (categoryId === null) {
    const topIds = store.ranking.slice(0, 4).map((item) => item.categoryId)
    showPreview(`其余分类 · ${monthLabel(store.month)}`, {
      ...monthRange(store.month),
      excludeCategoryIds: topIds,
    })
    return
  }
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
          DAILY LEDGER · {{ eyebrowPeriod }}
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
    </header>

    <!-- 到期固定支出便利贴提醒 -->
    <section v-if="dueTemplates.length" class="due-sticky-row" aria-label="固定支出提醒">
      <article
        v-for="(tpl, idx) in dueTemplates"
        :key="tpl.id"
        class="due-sticky-card"
        :class="`is-${dueBadgeText(tpl.billingDay).tone}`"
        :style="{ '--tilt': `${idx % 2 === 0 ? -0.6 : 0.6}deg` }"
      >
        <div class="due-head">
          <span class="due-pin">📌 固定支出提醒</span>
          <span class="due-badge" :class="`is-${dueBadgeText(tpl.billingDay).tone}`">
            {{ dueBadgeText(tpl.billingDay).label }}
          </span>
        </div>
        <div class="due-body">
          <strong class="due-title">{{ tpl.title }}</strong>
          <span class="due-sub">
            {{ tpl.categoryName }} · 每月 {{ tpl.billingDay }} 日
          </span>
        </div>
        <div class="due-foot">
          <span class="due-amount">-¥{{ formatMoney(tpl.amount) }}</span>
          <button
            type="button"
            class="due-btn"
            :disabled="triggeringTemplateId === tpl.id"
            @click="confirmDueTemplate(tpl)"
          >
            {{ triggeringTemplateId === tpl.id ? '入账中...' : '确认入账' }}
          </button>
        </div>
      </article>
    </section>

    <!-- 一句话极速记账条 -->
    <section class="card quick-record-bar">
      <div class="qrb-input-wrap">
        <span class="qrb-badge">⚡ 一句话记账</span>
        <input
          v-model="quickText"
          type="text"
          class="qrb-input"
          maxlength="200"
          :placeholder="typedPlaceholder"
          @keyup.enter="submitQuickRecord"
        />
        <button
          type="button"
          class="qrb-submit"
          :disabled="quickLoading || !quickText.trim()"
          @click="submitQuickRecord"
        >
          {{ quickLoading ? '解析中...' : '记一笔' }}
        </button>
      </div>
      <div v-if="lastQuickRecord" class="qrb-receipt-wrap">
        <ReceiptCard :record="lastQuickRecord" closable @close="lastQuickRecord = null" />
      </div>
    </section>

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
            <span v-else>
              今日可用 <MoneyText :value="insights?.dailyAllowance ?? dailyAvailable" /> / 天
              <template v-if="insights"> · 距月底 {{ insights.remainingDays }} 天</template>
            </span>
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
        <span class="kpi-icon is-success" aria-hidden="true">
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

    <!-- 实时消费洞察简报 -->
    <section v-if="insights && insights.highlights.length" class="card advisor-highlights">
      <span class="ah-title">实时洞察</span>
      <div class="ah-pills">
        <span v-for="(tip, idx) in insights.highlights" :key="idx" class="ah-pill">
          {{ tip }}
        </span>
      </div>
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
          v-for="(badge, index) in achievements.badges"
          :key="badge.code"
          class="achievement-badge"
          :class="{ 'is-unlocked': badge.unlocked }"
        >
          <span class="achievement-badge-mark" aria-hidden="true">
            <svg v-if="index === 0" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9L12 3z" />
            </svg>
            <svg v-else-if="index === 1" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 3c2 3.2 5 4.8 5 8.5a5 5 0 0 1-10 0C7 8.4 9.5 6.4 12 3z" />
              <path d="M12 16.5a2 2 0 0 1-2-2c0-1.2 1-2 2-3.2 1 1.2 2 2 2 3.2a2 2 0 0 1-2 2z" />
            </svg>
            <svg v-else-if="index === 2" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <rect x="3.5" y="5" width="17" height="15" rx="2.5" />
              <path d="M8 3v4M16 3v4M3.5 10h17" />
              <path d="m9.5 14.5 2 2 3.5-3.5" />
            </svg>
            <svg v-else-if="index === 3" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 3 3.5 7.5 12 12l8.5-4.5L12 3z" />
              <path d="M3.5 12 12 16.5l8.5-4.5" />
              <path d="M3.5 16.5 12 21l8.5-4.5" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M8 4h8v5a4 4 0 0 1-8 0V4z" />
              <path d="M8 6H5.5a1.5 1.5 0 0 0 0 3H8M16 6h2.5a1.5 1.5 0 0 1 0 3H16" />
              <path d="M12 13v4M9 20h6" />
            </svg>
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
  letter-spacing: 0.1em;
  color: var(--brand);
  text-transform: uppercase;
  white-space: nowrap;
}

.eyebrow-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--brand);
}

.page-head h1 {
  margin: 0;
  font-family: var(--font-display);
  font-size: clamp(26px, 2.8vw, 34px);
  line-height: 1.2;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--ink);
}

.hero-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.summary-pill {
  display: inline-flex;
  align-items: center;
  padding: 4px 12px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--muted);
}

.summary-pill strong {
  margin: 0 2px;
  color: var(--ink);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.pill-sep {
  margin: 0 4px;
  color: var(--muted-soft);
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
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 999px;
  box-shadow: var(--shadow-card);
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.ai-entry-bar:hover {
  border-color: var(--brand-line);
  box-shadow: 0 4px 14px -8px rgba(56, 51, 44, 0.2);
}

.finance-state {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.01em;
  color: var(--brand-dark);
  white-space: nowrap;
}

.finance-state.is-danger {
  color: var(--danger);
}

.finance-state.is-warning {
  color: var(--warning);
}

.finance-state.is-muted {
  color: var(--muted);
}

.finance-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--brand);
  box-shadow: 0 0 0 3px var(--brand-soft);
}

.finance-state.is-danger .finance-dot {
  background: var(--danger);
  box-shadow: 0 0 0 3px var(--danger-soft);
}

.finance-state.is-warning .finance-dot {
  background: var(--warning);
  box-shadow: 0 0 0 3px var(--butter-soft);
}

.ai-entry-divider {
  width: 1px;
  height: 16px;
  flex-shrink: 0;
  background: var(--line);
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
  font-size: 12px;
  color: var(--muted);
}

.ai-entry-right {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.ai-entry-kbd {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 22px;
  padding: 0 6px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--surface);
  color: var(--muted);
  font-family: var(--font-sans);
  font-size: 11px;
  font-weight: 500;
  line-height: 1;
}

.ai-entry-arrow {
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 50%;
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  transition: transform 0.16s ease, background 0.16s ease;
}

.ai-entry-trigger:hover .ai-entry-arrow {
  transform: translateX(1px);
  background: var(--brand);
  color: #ffffff;
}

.ai-entry-arrow svg {
  width: 13px;
  height: 13px;
}

.hero-status.is-warning {
  border-color: var(--butter-line);
  background: var(--warning-soft);
  color: var(--warning);
}

.hero-status.is-normal {
  border-color: var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.hero-meter.is-warning .hero-meter-usage {
  color: var(--warning);
  font-weight: 600;
}

.hero-meter.is-danger .hero-meter-usage,
.hero-meter-over {
  color: var(--danger);
  font-weight: 600;
}

.hero-meter.is-warning .hero-meter-track span {
  background: var(--warning);
}

.hero-meter.is-danger .hero-meter-track span {
  background: var(--danger);
}

.achievement-card {
  display: grid;
  grid-template-columns: minmax(190px, 0.9fr) minmax(0, 2.6fr);
  align-items: center;
  gap: 24px;
  margin-top: 14px;
  padding: 18px 22px;
  background: var(--surface);
}

.achievement-summary {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.achievement-flame {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--butter-line);
  border-radius: 10px;
  background: var(--butter-soft);
  color: var(--butter-ink);
}

.achievement-flame svg {
  width: 21px;
  height: 21px;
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
  font-size: 32px;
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
  border-radius: 9px;
  background: var(--surface-soft);
  opacity: 0.65;
  transition: border-color 0.16s ease, background 0.16s ease, opacity 0.16s ease;
}

.achievement-badge.is-unlocked {
  border-style: solid;
  border-color: var(--butter-line);
  background: var(--butter-soft);
  opacity: 1;
}

.achievement-badge-mark {
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: var(--surface);
  border: 1px solid var(--line);
  color: var(--muted-soft);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-top: 1px;
  transition: background-color 0.16s ease, border-color 0.16s ease, color 0.16s ease;
}

.achievement-badge-mark svg {
  width: 14px;
  height: 14px;
}

.achievement-badge.is-unlocked .achievement-badge-mark {
  background: var(--surface);
  border-color: var(--butter-line);
  color: var(--butter-ink);
  box-shadow: 0 2px 6px rgba(184, 111, 11, 0.14);
}

.achievement-badge-copy {
  min-width: 0;
}

.achievement-badge-copy strong {
  display: block;
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.achievement-badge-copy p {
  margin-top: 2px;
  overflow: hidden;
  font-size: 10.5px;
  line-height: 1.45;
  color: var(--muted);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.achievement-badge-progress {
  display: block;
  margin-top: 4px;
  font-size: 10.5px;
  font-variant-numeric: tabular-nums;
  color: var(--butter-ink);
  font-weight: 600;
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

/* ---------- 一句话极速记账 & 智能消费参谋 ---------- */
.quick-record-bar {
  margin-bottom: 16px;
  padding: 12px 16px;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.quick-record-bar:focus-within {
  border-color: var(--brand);
  box-shadow: 0 0 0 3px var(--brand-soft);
}

.qrb-input-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
}

.qrb-badge {
  flex-shrink: 0;
  padding: 4px 10px;
  border-radius: 8px;
  background: var(--butter-soft);
  border: 1px solid var(--butter-line);
  color: var(--ink);
  font-size: 12px;
  font-weight: 600;
}

.qrb-input {
  flex: 1;
  min-width: 0;
  height: 36px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 13.5px;
  color: var(--ink);
}

.qrb-input::placeholder {
  color: var(--muted-soft);
}

.qrb-submit {
  flex-shrink: 0;
  height: 34px;
  padding: 0 16px;
  border: none;
  border-radius: 9px;
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.qrb-submit:hover:not(:disabled) {
  background: var(--btn-primary-hover);
}

.qrb-submit:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.qrb-receipt-wrap {
  margin-top: 12px;
  padding-top: 12px;
  padding-bottom: 10px;
  border-top: 1px dashed var(--line-soft);
  display: flex;
  justify-content: flex-start;
}

.advisor-highlights {
  margin-top: 16px;
  padding: 12px 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.ah-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--brand-dark);
  white-space: nowrap;
}

.ah-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ah-pill {
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--brand-soft);
  color: var(--ink-soft);
  font-size: 12px;
}

@media (max-width: 960px) {
  .advisor-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 600px) {
  .qrb-badge {
    display: none;
  }
}

.due-sticky-row {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.due-sticky-card {
  position: relative;
  padding: 12px 14px;
  border-radius: 12px;
  background: var(--surface-soft);
  border: 1px solid var(--butter-line);
  box-shadow: 0 4px 10px rgba(56, 51, 44, 0.08);
  transform: rotate(var(--tilt, 0deg));
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.due-sticky-card:hover {
  transform: rotate(0deg) translateY(-2px);
  box-shadow: 0 6px 16px rgba(56, 51, 44, 0.14);
}

.due-sticky-card.is-overdue {
  background: var(--surface-soft);
  border-color: rgba(180, 83, 60, 0.42);
}

.due-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.due-pin {
  font-size: 11px;
  font-weight: 600;
  color: var(--warning);
}

.due-sticky-card.is-overdue .due-pin {
  color: var(--danger);
}

.due-badge {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--butter-soft);
  color: var(--ink);
}

.due-badge.is-today {
  background: var(--butter);
  color: #222322;
}

.due-badge.is-overdue {
  background: var(--danger);
  color: #fdfcf7;
}

.due-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.due-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.due-sub {
  font-size: 12px;
  color: var(--ink-muted);
}

.due-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--line);
}

.due-amount {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.due-btn {
  padding: 5px 12px;
  border-radius: 8px;
  border: 1px solid var(--btn-primary-bg);
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 0.15s ease, transform 0.15s ease;
}

.due-btn:hover:not(:disabled) {
  opacity: 0.9;
  transform: translateY(-1px);
}

.due-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
</style>

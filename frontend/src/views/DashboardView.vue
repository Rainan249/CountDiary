<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useLedgerStore } from '@/stores/ledger'
import { clearToken } from '@/utils/token'
import { formatMoney } from '@/utils/format'
import { monthLabel } from '@/utils/date'
import TrendChart from '@/components/TrendChart.vue'
import CategoryDonut from '@/components/CategoryDonut.vue'
import MonthlyBars from '@/components/MonthlyBars.vue'
import ExpenseCalendar from '@/components/ExpenseCalendar.vue'
import BudgetPanel from '@/components/BudgetPanel.vue'
import RecordsPanel from '@/components/RecordsPanel.vue'
import TemplatesPanel from '@/components/TemplatesPanel.vue'
import AiChatDrawer from '@/components/AiChatDrawer.vue'
import DiagnosisDialog from '@/components/DiagnosisDialog.vue'

const store = useLedgerStore()
const router = useRouter()
const aiOpen = ref(false)
const diagnosisOpen = ref(false)
const refreshing = ref(false)

onMounted(() => {
  void store.bootstrap().catch(() => undefined)
})

const monthModel = computed({
  get: () => store.month,
  set: (value: string) => {
    void store.setMonth(value).catch(() => undefined)
  },
})

const nickname = computed(() => store.me?.nickname ?? '同学')

const kpis = computed(() => {
  const balance = store.overview?.balance ?? 0
  return [
    {
      key: 'balance',
      label: '剩余结余',
      value: `¥${formatMoney(balance)}`,
      hint: balance >= 0 ? '收支为正，继续保持' : '支出超过收入',
      tone: 'balance',
    },
    {
      key: 'expense',
      label: '本月支出',
      value: `¥${formatMoney(store.overview?.totalExpense)}`,
      hint: `${store.overview?.expenseCount ?? 0} 笔消费`,
      tone: 'expense',
    },
    {
      key: 'income',
      label: '本月收入',
      value: `¥${formatMoney(store.overview?.totalIncome)}`,
      hint: `${store.overview?.incomeCount ?? 0} 笔入账`,
      tone: 'income',
    },
  ]
})

async function refresh(): Promise<void> {
  refreshing.value = true
  try {
    await store.refreshAll()
    ElMessage.success('数据已刷新')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    refreshing.value = false
  }
}

function onUserCommand(command: string): void {
  if (command !== 'logout') return
  clearToken()
  ElMessage.success('已退出登录')
  void router.push({ name: 'login' })
}
</script>

<template>
  <div v-loading="store.loading" class="app-shell">
    <header class="app-header">
      <div class="brand">
        <div class="brand-mark" aria-hidden="true">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.9"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <rect x="4.5" y="3.5" width="15" height="17" rx="3.2" />
            <path d="M8.5 8h7M8.5 12h7M8.5 16h4.5" />
          </svg>
        </div>
        <div class="brand-text">
          <h1>记账小助手</h1>
        </div>
      </div>

      <div class="header-actions">
        <el-date-picker
          v-model="monthModel"
          type="month"
          value-format="YYYY-MM"
          format="YYYY 年 MM 月"
          :clearable="false"
          class="month-picker"
        />
        <el-button class="ghost-action" :loading="refreshing" @click="refresh">刷新</el-button>
        <el-dropdown @command="onUserCommand">
          <span class="user-chip">
            <span class="user-avatar">{{ nickname.slice(0, 1) }}</span>
            {{ nickname }}
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <main class="dashboard">
      <section class="page-intro">
        <div>
          <h1>你好，{{ nickname }}</h1>
          <p>今天每笔账都要记？本月已打卡 {{ store.heatmap?.zeroExpenseDays ?? 0 }} 个零消费日</p>
        </div>
        <div class="intro-actions">
          <el-button class="soft-action" @click="diagnosisOpen = true">月度诊断</el-button>
          <el-button class="ai-action" @click="aiOpen = true">AI 记账</el-button>
        </div>
      </section>

      <section class="overview">
        <header class="section-head">
          <div>
            <h2>现款概览</h2>
            <p>看看本月钱的流动方向</p>
          </div>
        </header>
        <div class="overview-strip">
          <article
            v-for="kpi in kpis"
            :key="kpi.key"
            :class="['overview-tile', `tone-${kpi.tone}`]"
          >
            <p class="overview-label">{{ kpi.label }}</p>
            <p class="overview-value">{{ kpi.value }}</p>
            <p class="overview-hint">{{ kpi.hint }}</p>
          </article>
        </div>
      </section>

      <section class="dashboard-grid">
        <article class="panel span-8">
          <header class="panel-head">
            <div>
              <h2>每日支出趋势</h2>
              <p>{{ monthLabel(store.month) }}，按实际消费日期统计</p>
            </div>
          </header>
          <TrendChart />
        </article>

        <article class="panel span-4">
          <header class="panel-head">
            <div>
              <h2>预算执行</h2>
              <p>月度总预算与日均可用</p>
            </div>
          </header>
          <BudgetPanel />
        </article>

        <article class="panel span-8">
          <header class="panel-head">
            <div>
              <h2>账单流水</h2>
              <p>支持筛选、编辑、删除与导出</p>
            </div>
            <span class="panel-badge">{{ store.recordTotal }} 笔</span>
          </header>
          <RecordsPanel />
        </article>

        <article class="panel span-4 panel-fill">
          <header class="panel-head">
            <div>
              <h2>分类消耗</h2>
              <p>本月支出结构</p>
            </div>
          </header>
          <CategoryDonut />
        </article>

        <article class="panel span-4">
          <header class="panel-head">
            <div>
              <h2>消费日历</h2>
              <p>每天花了多少，一眼看清</p>
            </div>
          </header>
          <ExpenseCalendar />
        </article>

        <article class="panel span-4">
          <header class="panel-head">
            <div>
              <h2>近 6 个月收支</h2>
              <p>看长期节奏，而不是单日情绪</p>
            </div>
          </header>
          <MonthlyBars />
        </article>

        <article class="panel span-4">
          <header class="panel-head">
            <div>
              <h2>固定支出</h2>
              <p>校园网、话费、会员别忘交</p>
            </div>
          </header>
          <TemplatesPanel />
        </article>
      </section>
    </main>

    <AiChatDrawer v-model="aiOpen" />
    <DiagnosisDialog v-model="diagnosisOpen" />
  </div>
</template>

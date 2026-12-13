import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'
import type {
  Category,
  CategoryRankingItem,
  DailyAmount,
  HeatmapData,
  MonthlyComparisonItem,
  MonthlyOverview,
  RecurringTemplate,
  RecordItem,
  RecordRange,
  UserAchievements,
  UserInfo,
  BudgetOverview,
  VaultSummary,
} from '@/types'
import {
  analyticsApi,
  authApi,
  budgetApi,
  categoryApi,
  recordApi,
  templateApi,
  vaultApi,
} from '@/api'
import { currentMonth, monthRange, todayStr, weekRange, yearRange } from '@/utils/date'
import { useAiChatStore } from '@/stores/aiChat'

export const useLedgerStore = defineStore('ledger', () => {
  const me = ref<UserInfo | null>(null)
  const achievements = ref<UserAchievements | null>(null)
  const month = ref(currentMonth())
  const categories = ref<Category[]>([])
  const overview = ref<MonthlyOverview | null>(null)
  const budget = ref<BudgetOverview | null>(null)
  const ranking = ref<CategoryRankingItem[]>([])
  const trend = ref<DailyAmount[]>([])
  const heatmap = ref<HeatmapData | null>(null)
  const comparison = ref<MonthlyComparisonItem[]>([])
  const vault = ref<VaultSummary | null>(null)
  const templates = ref<RecurringTemplate[]>([])
  const records = ref<RecordItem[]>([])
  const recordTotal = ref(0)
  const trashTotal = ref(0)
  const page = ref(1)
  const size = ref(10)
  const filters = reactive<{
    categoryId?: number
    keyword: string
    date?: string
    range?: RecordRange
  }>({ keyword: '' })
  const recordSummary = ref({ expense: 0, count: 0 })
  const summaryLoading = ref(false)
  const loading = ref(false)
  const recordsLoading = ref(false)
  const templatesLoading = ref(false)
  const aiDrawerOpen = ref(false)
  let summarySeq = 0
  let recordsSeq = 0
  let dashboardSeq = 0
  let budgetSeq = 0
  let bootstrapSeq = 0
  let vaultSeq = 0
  let templatesSeq = 0
  let trashSeq = 0

  const expenseCategories = computed(() => categories.value.filter((item) => item.type === 1))
  const systemExpenseCategories = computed(() =>
    expenseCategories.value.filter((item) => !item.custom),
  )
  const customExpenseCategories = computed(() =>
    expenseCategories.value.filter((item) => Boolean(item.custom)),
  )

  function openAiDrawer(): void {
    aiDrawerOpen.value = true
  }

  async function refreshDashboard(): Promise<void> {
    const seq = ++dashboardSeq
    const bSeq = ++budgetSeq
    const targetMonth = month.value
    const range = monthRange(targetMonth)
    const [overviewData, budgetData, rankingData, trendData, heatmapData, comparisonData, vaultData, achievementData] =
      await Promise.all([
        analyticsApi.overview(targetMonth),
        budgetApi.get(targetMonth),
        analyticsApi.categoryRanking(range),
        analyticsApi.dailyTrend(targetMonth),
        analyticsApi.heatmap(targetMonth),
        analyticsApi.monthlyComparison(6),
        vaultApi.summary(),
        authApi.getAchievements(),
      ])
    if (seq !== dashboardSeq) return
    overview.value = overviewData
    if (bSeq === budgetSeq) {
      budget.value = budgetData
    }
    ranking.value = rankingData
    trend.value = trendData
    heatmap.value = heatmapData
    comparison.value = comparisonData
    vault.value = vaultData
    achievements.value = achievementData
  }

  async function loadVaultSummary(): Promise<void> {
    const seq = ++vaultSeq
    const data = await vaultApi.summary()
    if (seq !== vaultSeq) return
    vault.value = data
  }

  function resolvePeriod(): {
    mode: 'today' | 'week' | 'month' | 'year' | 'all' | 'date' | 'custom-month'
    label: string
    startDate?: string
    endDate?: string
  } {
    if (filters.date) {
      return {
        mode: 'date',
        label: '指定日期',
        startDate: filters.date,
        endDate: filters.date,
      }
    }
    if (filters.range === 'today') {
      const today = todayStr()
      return { mode: 'today', label: '本日', startDate: today, endDate: today }
    }
    if (filters.range === 'week') {
      return { mode: 'week', label: '本周', ...weekRange() }
    }
    if (filters.range === 'month') {
      return { mode: 'month', label: '本月', ...monthRange(month.value) }
    }
    if (filters.range === 'year') {
      return { mode: 'year', label: '本年', ...yearRange() }
    }
    if (filters.range === 'all') {
      return { mode: 'all', label: '全部' }
    }
    return { mode: 'custom-month', label: '按月', ...monthRange(month.value) }
  }

  const recordPeriod = computed(resolvePeriod)

  function recordRange(): { startDate?: string; endDate?: string } {
    const period = recordPeriod.value
    return { startDate: period.startDate, endDate: period.endDate }
  }

  async function loadRecordSummary(): Promise<void> {
    const seq = ++summarySeq
    const range = recordRange()
    summaryLoading.value = true
    try {
      const list = await recordApi.listAll({
        startDate: range.startDate,
        endDate: range.endDate,
        categoryId: filters.categoryId || undefined,
        keyword: filters.keyword.trim() || undefined,
      })
      if (seq !== summarySeq) return
      let expense = 0
      for (const record of list) {
        expense += record.amount
      }
      recordSummary.value = {
        expense: Number(expense.toFixed(2)),
        count: list.length,
      }
    } catch {
      if (seq === summarySeq) {
        recordSummary.value = { expense: 0, count: 0 }
      }
    } finally {
      if (seq === summarySeq) summaryLoading.value = false
    }
  }

  async function loadRecords(): Promise<void> {
    const seq = ++recordsSeq
    recordsLoading.value = true
    try {
      const range = recordRange()
      if (page.value === 1) {
        void loadRecordSummary().catch(() => undefined)
      }
      const result = await recordApi.list({
        page: page.value,
        size: size.value,
        startDate: range.startDate,
        endDate: range.endDate,
        categoryId: filters.categoryId || undefined,
        keyword: filters.keyword.trim() || undefined,
      })
      if (seq !== recordsSeq) return
      records.value = result.list
      recordTotal.value = result.total
    } finally {
      if (seq === recordsSeq) recordsLoading.value = false
    }
  }

  async function loadTemplates(): Promise<void> {
    const seq = ++templatesSeq
    templatesLoading.value = true
    try {
      const data = await templateApi.list()
      if (seq !== templatesSeq) return
      templates.value = data
    } finally {
      if (seq === templatesSeq) templatesLoading.value = false
    }
  }

  async function loadCategories(): Promise<void> {
    const list = await categoryApi.list()
    categories.value = list
  }

  async function loadTrashCount(): Promise<void> {
    const seq = ++trashSeq
    try {
      const result = await recordApi.listTrash({ page: 1, size: 1 })
      if (seq !== trashSeq) return
      trashTotal.value = result.total
    } catch {
      // 忽略徽标角标加载失败，不打断主流程
    }
  }

  async function bootstrap(): Promise<void> {
    const seq = ++bootstrapSeq
    loading.value = true
    try {
      const [user, categoryList] = await Promise.all([authApi.getMe(), categoryApi.list()])
      if (seq !== bootstrapSeq) return
      me.value = user
      categories.value = categoryList
      useAiChatStore().bindUser(user.id)
      await Promise.all([refreshDashboard(), loadRecords(), loadTemplates(), loadTrashCount()])
    } finally {
      if (seq === bootstrapSeq) loading.value = false
    }
  }

  function reset(): void {
    summarySeq += 1
    recordsSeq += 1
    dashboardSeq += 1
    budgetSeq += 1
    bootstrapSeq += 1
    vaultSeq += 1
    templatesSeq += 1
    trashSeq += 1

    me.value = null
    achievements.value = null
    month.value = currentMonth()
    categories.value = []
    overview.value = null
    budget.value = null
    ranking.value = []
    trend.value = []
    heatmap.value = null
    comparison.value = []
    vault.value = null
    templates.value = []
    records.value = []
    recordTotal.value = 0
    trashTotal.value = 0
    page.value = 1
    filters.categoryId = undefined
    filters.keyword = ''
    filters.date = undefined
    filters.range = undefined
    recordSummary.value = { expense: 0, count: 0 }
    summaryLoading.value = false
    loading.value = false
    recordsLoading.value = false
    templatesLoading.value = false
    aiDrawerOpen.value = false
  }

  async function setMonth(value: string): Promise<void> {
    if (!value || value === month.value) return
    month.value = value
    page.value = 1
    await Promise.all([refreshDashboard(), loadRecords()])
  }

  async function searchRecords(): Promise<void> {
    page.value = 1
    await loadRecords()
  }

  async function resetFilters(): Promise<void> {
    filters.categoryId = undefined
    filters.keyword = ''
    filters.date = undefined
    filters.range = undefined
    await searchRecords()
  }

  async function changePage(value: number): Promise<void> {
    page.value = value
    await loadRecords()
  }

  async function refreshAll(): Promise<void> {
    await Promise.all([
      refreshDashboard(),
      loadRecords(),
      loadTemplates(),
      loadTrashCount(),
      page.value === 1 ? Promise.resolve() : loadRecordSummary(),
    ])
  }

  async function silentRefresh(): Promise<void> {
    await Promise.all([
      refreshDashboard(),
      loadRecords(),
      page.value === 1 ? Promise.resolve() : loadRecordSummary(),
    ])
  }

  async function saveBudget(amount: number): Promise<void> {
    await budgetApi.set({ targetMonth: month.value, amount })
    await refreshDashboard()
  }

  /** 单独拉取当前月份预算：预算页直链进入或切换月份时用于回填已保存额度 */
  async function loadBudget(): Promise<void> {
    const seq = ++budgetSeq
    const data = await budgetApi.get(month.value)
    if (seq !== budgetSeq) return
    budget.value = data
  }

  async function exportRecords(): Promise<void> {
    const range = recordRange()
    await recordApi.download({
      startDate: range.startDate,
      endDate: range.endDate,
      categoryId: filters.categoryId || undefined,
      keyword: filters.keyword.trim() || undefined,
    })
  }

  async function triggerTemplate(templateId: number): Promise<void> {
    await templateApi.trigger(templateId)
    await refreshAll()
  }

  async function removeTemplate(templateId: number): Promise<void> {
    await templateApi.remove(templateId)
    await loadTemplates()
  }

  return {
    me,
    achievements,
    month,
    categories,
    overview,
    budget,
    ranking,
    trend,
    heatmap,
    comparison,
    vault,
    templates,
    records,
    recordTotal,
    trashTotal,
    recordPeriod,
    recordSummary,
    summaryLoading,
    page,
    size,
    filters,
    loading,
    recordsLoading,
    templatesLoading,
    aiDrawerOpen,
    expenseCategories,
    systemExpenseCategories,
    customExpenseCategories,
    bootstrap,
    reset,
    setMonth,
    loadCategories,
    loadRecords,
    loadTrashCount,
    searchRecords,
    resetFilters,
    changePage,
    refreshAll,
    silentRefresh,
    saveBudget,
    exportRecords,
    triggerTemplate,
    removeTemplate,
    loadTemplates,
    refreshDashboard,
    loadVaultSummary,
    loadBudget,
    openAiDrawer,
  }
})

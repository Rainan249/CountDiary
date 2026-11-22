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
  RecordType,
  UserInfo,
  BudgetOverview,
} from '@/types'
import {
  analyticsApi,
  authApi,
  budgetApi,
  categoryApi,
  recordApi,
  templateApi,
} from '@/api'
import { currentMonth, monthRange } from '@/utils/date'

export const useLedgerStore = defineStore('ledger', () => {
  const me = ref<UserInfo | null>(null)
  const month = ref(currentMonth())
  const categories = ref<Category[]>([])
  const overview = ref<MonthlyOverview | null>(null)
  const budget = ref<BudgetOverview | null>(null)
  const ranking = ref<CategoryRankingItem[]>([])
  const trend = ref<DailyAmount[]>([])
  const heatmap = ref<HeatmapData | null>(null)
  const comparison = ref<MonthlyComparisonItem[]>([])
  const templates = ref<RecurringTemplate[]>([])
  const records = ref<RecordItem[]>([])
  const recordTotal = ref(0)
  const page = ref(1)
  const size = ref(10)
  const filters = reactive<{
    type?: RecordType
    categoryId?: number
    keyword: string
  }>({ keyword: '' })
  const loading = ref(false)
  const recordsLoading = ref(false)
  const templatesLoading = ref(false)

  const expenseCategories = computed(() => categories.value.filter((item) => item.type === 1))
  const incomeCategories = computed(() => categories.value.filter((item) => item.type === 2))

  async function refreshDashboard(): Promise<void> {
    const range = monthRange(month.value)
    const [overviewData, budgetData, rankingData, trendData, heatmapData, comparisonData] = await Promise.all([
      analyticsApi.overview(month.value),
      budgetApi.get(month.value),
      analyticsApi.categoryRanking(range),
      analyticsApi.dailyTrend(month.value),
      analyticsApi.heatmap(month.value),
      analyticsApi.monthlyComparison(6),
    ])
    overview.value = overviewData
    budget.value = budgetData
    ranking.value = rankingData
    trend.value = trendData
    heatmap.value = heatmapData
    comparison.value = comparisonData
  }

  async function loadRecords(): Promise<void> {
    recordsLoading.value = true
    try {
      const range = monthRange(month.value)
      const result = await recordApi.list({
        page: page.value,
        size: size.value,
        startDate: range.startDate,
        endDate: range.endDate,
        type: filters.type || undefined,
        categoryId: filters.categoryId || undefined,
        keyword: filters.keyword.trim() || undefined,
      })
      records.value = result.list
      recordTotal.value = result.total
    } finally {
      recordsLoading.value = false
    }
  }

  async function loadTemplates(): Promise<void> {
    templatesLoading.value = true
    try {
      templates.value = await templateApi.list()
    } finally {
      templatesLoading.value = false
    }
  }

  async function bootstrap(): Promise<void> {
    loading.value = true
    try {
      const [user, categoryList] = await Promise.all([authApi.getMe(), categoryApi.list()])
      me.value = user
      categories.value = categoryList
      await Promise.all([refreshDashboard(), loadRecords(), loadTemplates()])
    } finally {
      loading.value = false
    }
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
    filters.type = undefined
    filters.categoryId = undefined
    filters.keyword = ''
    await searchRecords()
  }

  async function changePage(value: number): Promise<void> {
    page.value = value
    await loadRecords()
  }

  async function refreshAll(): Promise<void> {
    await Promise.all([refreshDashboard(), loadRecords(), loadTemplates()])
  }

  async function silentRefresh(): Promise<void> {
    await Promise.all([refreshDashboard(), loadRecords()])
  }

  async function saveBudget(amount: number): Promise<void> {
    await budgetApi.set({ targetMonth: month.value, amount })
    await refreshDashboard()
  }

  async function exportRecords(): Promise<void> {
    const range = monthRange(month.value)
    await recordApi.download({
      startDate: range.startDate,
      endDate: range.endDate,
      type: filters.type || undefined,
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
    month,
    categories,
    overview,
    budget,
    ranking,
    trend,
    heatmap,
    comparison,
    templates,
    records,
    recordTotal,
    page,
    size,
    filters,
    loading,
    recordsLoading,
    templatesLoading,
    expenseCategories,
    incomeCategories,
    bootstrap,
    setMonth,
    loadRecords,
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
  }
})

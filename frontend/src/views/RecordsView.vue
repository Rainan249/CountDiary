<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { RecordItem, RecordRange } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { currentMonth, monthLabel } from '@/utils/date'
import { SOURCE_LABELS, formatMoney } from '@/utils/format'
import RecordFormDialog from '@/components/RecordFormDialog.vue'
import MoneyText from '@/components/MoneyText.vue'

const store = useLedgerStore()
const route = useRoute()
const router = useRouter()
const recordDialogOpen = ref(false)
const editingRecord = ref<RecordItem | null>(null)
const exporting = ref(false)

const activeCategoryName = computed(
  () => store.expenseCategories.find((item) => item.id === store.filters.categoryId)?.name,
)

const periodTitle = computed(() =>
  store.recordPeriod.mode === 'custom-month'
    ? monthLabel(store.month)
    : store.recordPeriod.label,
)

const periodRangeText = computed(() => {
  const period = store.recordPeriod
  if (period.mode === 'all') return '不限日期'
  if (!period.startDate) return ''
  return period.startDate === period.endDate
    ? period.startDate
    : `${period.startDate} 至 ${period.endDate}`
})

const recordContext = computed(() => {
  const parts = [periodTitle.value, periodRangeText.value, `共 ${store.recordTotal} 笔记录`]
  if (activeCategoryName.value) parts.push(activeCategoryName.value)
  return parts.filter(Boolean).join(' · ')
})

const budgetAlert = computed(() => {
  const budget = store.budget
  if (!budget?.hasBudget) return null
  const rate = budget.usageRate
  if (rate > 100) {
    return {
      tone: 'danger',
      label: '本月生活费已超支',
      detail: `已用 ${rate.toFixed(1)}%，超出预算 ¥${formatMoney(Math.abs(budget.remainingAmount))}`,
      rate,
    }
  }
  if (rate >= 80) {
    return {
      tone: 'warning',
      label: '本月生活费进入预警区',
      detail: `剩余 ¥${formatMoney(budget.remainingAmount)}，日均可用 ¥${formatMoney(budget.dailyAvailable)}`,
      rate,
    }
  }
  return null
})

const rangeMode = computed<RecordRange | null>(() => {
  if (store.filters.date || !store.filters.range) return null
  return store.filters.range
})

const rangeOptions: Array<{ value: RecordRange; label: string }> = [
  { value: 'today', label: '本日' },
  { value: 'week', label: '本周' },
  { value: 'month', label: '本月' },
  { value: 'year', label: '本年' },
  { value: 'all', label: '全部' },
]

const emptyText = computed(() => {
  if (store.filters.date) return `${store.filters.date} 没有账单，点右上角“记一笔”开始`
  if (store.filters.range === 'today') return '本日还没有账单，点右上角“记一笔”开始'
  if (store.filters.range === 'week') return '本周还没有账单，点右上角“记一笔”开始'
  if (store.filters.range === 'year') return '本年还没有账单，点右上角“记一笔”开始'
  if (store.filters.range === 'all') return '还没有任何账单，点右上角“记一笔”开始'
  return '本月还没有账单，点右上角“记一笔”开始'
})

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/
const DATE_PATTERN = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/
const RANGE_PATTERN = /^(today|week|month|year|all)$/

function queryValue(value: unknown): string | undefined {
  if (Array.isArray(value)) {
    return typeof value[0] === 'string' ? value[0] : undefined
  }
  return typeof value === 'string' && value !== '' ? value : undefined
}

async function syncRouteFilters(): Promise<void> {
  const monthParam = queryValue(route.query.month)
  const dateParam = queryValue(route.query.date)
  const categoryParam = queryValue(route.query.categoryId)
  const rangeParam = queryValue(route.query.range)
  const keywordParam = queryValue(route.query.keyword)

  const drillMonth = monthParam && MONTH_PATTERN.test(monthParam) ? monthParam : undefined
  const drillDate = dateParam && DATE_PATTERN.test(dateParam) ? dateParam : undefined
  const drillRange =
    rangeParam && RANGE_PATTERN.test(rangeParam) ? (rangeParam as RecordRange) : undefined
  const drillCategory =
    categoryParam && /^\d+$/.test(categoryParam) ? Number(categoryParam) : undefined
  const drillKeyword = keywordParam?.trim() || undefined

  if (
    !drillMonth &&
    !drillDate &&
    !drillRange &&
    drillCategory === undefined &&
    !drillKeyword
  ) {
    const hasActiveFilters =
      store.filters.date !== undefined ||
      store.filters.range !== undefined ||
      store.filters.categoryId !== undefined ||
      store.filters.keyword !== ''
    if (!hasActiveFilters) return
    store.filters.date = undefined
    store.filters.range = undefined
    store.filters.categoryId = undefined
    store.filters.keyword = ''
    store.page = 1
    await store.loadRecords()
    return
  }

  const quickRange = drillRange !== undefined && drillRange !== 'all'
  const targetMonth = drillDate
    ? drillDate.slice(0, 7)
    : quickRange
      ? currentMonth()
      : (drillMonth ?? store.month)
  store.filters.date = drillDate
  store.filters.range = drillDate ? undefined : drillRange
  store.filters.categoryId = drillCategory
  store.filters.keyword = drillKeyword ?? ''
  store.page = 1

  if (targetMonth !== store.month) {
    await store.setMonth(targetMonth)
  } else {
    await store.loadRecords()
  }
}

watch(
  () => [
    route.query.month,
    route.query.categoryId,
    route.query.date,
    route.query.range,
    route.query.keyword,
  ],
  () => {
    void syncRouteFilters().catch(() => undefined)
  },
  { immediate: true },
)

function setRange(mode: RecordRange): void {
  void router.replace({ name: 'records', query: { range: mode } }).catch(() => undefined)
}

function onDateFilterChange(value: string | number | Date | null): void {
  const date = typeof value === 'string' ? value : ''
  if (!date) {
    void router
      .replace({ name: 'records', query: { month: store.month } })
      .catch(() => undefined)
    return
  }
  void router.replace({ name: 'records', query: { date } }).catch(() => undefined)
}

/** Element Plus 表格插槽擦除了行类型，数据源固定为 store.records */
function rowRecord(row: unknown): RecordItem {
  return row as RecordItem
}

function sourceClass(source: number): string {
  if (source === 1) return 'is-template'
  if (source === 2) return 'is-ai'
  return 'is-manual'
}

function openCreate(): void {
  editingRecord.value = null
  recordDialogOpen.value = true
}

function openEdit(record: RecordItem): void {
  editingRecord.value = record
  recordDialogOpen.value = true
}

async function remove(record: RecordItem): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除「${record.remark || record.categoryName}」这笔账单？`,
      '删除账单',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await recordApi.remove(record.id)
    ElMessage.success('已删除')
    await store.refreshAll()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

async function exportExcel(): Promise<void> {
  exporting.value = true
  try {
    await store.exportRecords()
    ElMessage.success('导出已开始')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    exporting.value = false
  }
}

function applyFilters(): void {
  void store.searchRecords().catch(() => undefined)
}

function resetFilters(): void {
  void store.resetFilters().catch(() => undefined)
  if (Object.keys(route.query).length) {
    void router.replace({ name: 'records', query: {} }).catch(() => undefined)
  }
}

function changePage(value: number): void {
  void store.changePage(value).catch(() => undefined)
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>账单流水</h1>
        <p>{{ recordContext }}</p>
      </div>
      <div class="page-actions">
        <div class="range-switch" role="group" aria-label="账单范围">
          <button
            v-for="option in rangeOptions"
            :key="option.value"
            type="button"
            class="range-switch-item"
            :class="{ 'is-active': rangeMode === option.value }"
            @click="setRange(option.value)"
          >
            {{ option.label }}
          </button>
        </div>
        <el-button :loading="exporting" @click="exportExcel">导出 Excel</el-button>
        <el-button type="primary" @click="openCreate">记一笔</el-button>
      </div>
    </header>

    <div
      v-if="budgetAlert"
      class="records-budget-alert"
      :class="`is-${budgetAlert.tone}`"
      role="status"
    >
      <span class="records-budget-mark" aria-hidden="true">!</span>
      <div class="records-budget-copy">
        <strong>{{ budgetAlert.label }}</strong>
        <p>{{ budgetAlert.detail }}</p>
      </div>
      <span class="records-budget-rate">已用 {{ budgetAlert.rate.toFixed(1) }}%</span>
    </div>

    <div class="card records-toolbar-card">
      <div class="records-toolbar">
        <div class="records-filters">
          <el-input
            v-model="store.filters.keyword"
            placeholder="搜索备注，如：麻辣烫"
            clearable
            style="width: 220px"
            @keyup.enter="applyFilters"
            @clear="applyFilters"
          />
          <el-select
            v-model="store.filters.categoryId"
            placeholder="全部分类"
            clearable
            filterable
            style="width: 140px"
            @change="applyFilters"
          >
            <el-option
              v-for="item in store.expenseCategories"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
          <el-date-picker
            v-model="store.filters.date"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="指定日期"
            clearable
            style="width: 150px"
            @change="onDateFilterChange"
          />
          <el-button @click="resetFilters">重置</el-button>
        </div>
        <span class="muted small">支持本日 / 本周 / 本月 / 本年 / 全部与指定日期，筛选即时生效</span>
      </div>
    </div>

    <div class="card records-summary" aria-live="polite">
      <span class="records-summary-label">查询汇总</span>
      <div class="records-summary-metrics">
        <div class="summary-metric">
          <span>累计消费</span>
          <strong class="num">
            <template v-if="store.summaryLoading">—</template>
            <MoneyText v-else :value="store.recordSummary.expense" />
          </strong>
        </div>
        <span class="summary-divider" aria-hidden="true" />
        <div class="summary-metric">
          <span>消费笔数</span>
          <strong class="num">
            {{ store.summaryLoading ? '—' : `${store.recordSummary.count} 笔` }}
          </strong>
        </div>
      </div>
    </div>

    <div class="card records-table-card">
      <div class="records-table-scroll">
        <el-table
          v-loading="store.recordsLoading"
          :data="store.records"
          class="records-table"
          :empty-text="emptyText"
        >
          <el-table-column prop="recordDate" label="日期" width="108" />
          <el-table-column label="分类" min-width="120">
            <template #default="{ row }">
              <span class="category-cell">
                <span class="dot" :style="{ background: row.categoryColor }" />
                {{ row.categoryName }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="112" align="right">
            <template #default="{ row }">
              <MoneyText :value="row.amount" sign="-" class="is-expense" />
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <span :class="{ muted: !row.remark }">{{ row.remark || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="82" align="center">
            <template #default="{ row }">
              <el-tag size="small" :class="['source-tag', sourceClass(row.source)]">
                {{ SOURCE_LABELS[row.source as 0 | 1 | 2] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="112" align="right">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link type="primary" @click="openEdit(rowRecord(row))">编辑</el-button>
                <span class="action-divider" aria-hidden="true" />
                <el-button link type="danger" @click="remove(rowRecord(row))">删除</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="records-footer">
        <span class="muted small">共 {{ store.recordTotal }} 笔</span>
        <el-pagination
          :current-page="store.page"
          :page-size="store.size"
          :total="store.recordTotal"
          layout="prev, pager, next"
          background
          @current-change="changePage"
        />
      </div>
    </div>

    <RecordFormDialog v-model="recordDialogOpen" :record="editingRecord" />
  </div>
</template>

<style scoped>
.records-budget-alert {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  padding: 11px 16px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface);
}

.records-budget-alert.is-warning {
  border-color: #eadfc8;
  background: linear-gradient(90deg, #fbf2e3, #fffdf8 70%);
  color: #8c672c;
}

.records-budget-alert.is-danger {
  border-color: rgba(181, 72, 60, 0.3);
  background: linear-gradient(90deg, #fbeeeb, #fffdf8 70%);
  color: #a33f34;
}

.records-budget-mark {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid currentColor;
  border-radius: 50%;
  font-size: 12px;
  font-weight: 700;
  line-height: 1;
}

.records-budget-copy {
  min-width: 0;
}

.records-budget-copy strong {
  font-size: 12.5px;
  font-weight: 600;
}

.records-budget-copy p {
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.5;
  opacity: 0.78;
}

.records-budget-rate {
  margin-left: auto;
  flex-shrink: 0;
  padding: 3px 10px;
  border: 1px solid currentColor;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

@media (max-width: 560px) {
  .records-budget-alert {
    align-items: flex-start;
  }

  .records-budget-rate {
    display: none;
  }
}
</style>

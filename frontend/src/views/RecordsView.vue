<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { RecordItem, RecordRange } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { currentMonth, monthLabel } from '@/utils/date'
import { SOURCE_LABELS, formatMoney } from '@/utils/format'
import { getToken } from '@/utils/token'
import RecordFormDialog from '@/components/RecordFormDialog.vue'
import RecordTrashDrawer from '@/components/RecordTrashDrawer.vue'
import RecordImportDialog from '@/components/RecordImportDialog.vue'
import ReceiptLightboxDialog from '@/components/ReceiptLightboxDialog.vue'
import CategoryManagerDialog from '@/components/CategoryManagerDialog.vue'
import MoneyText from '@/components/MoneyText.vue'
import CategorySticker from '@/components/CategorySticker.vue'

const store = useLedgerStore()
const route = useRoute()
const router = useRouter()
const recordDialogOpen = ref(false)
const trashDrawerOpen = ref(false)
const importDialogOpen = ref(false)
const categoryManagerOpen = ref(false)
const receiptPreviewOpen = ref(false)
const receiptPreviewPath = ref<string | null>(null)
const receiptPreviewTitle = ref('消费凭证预览')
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
  const mode = store.recordPeriod.mode
  if (mode !== 'month' && mode !== 'custom-month') return null
  const budget = store.budget
  if (!budget?.hasBudget) return null
  const periodName = monthLabel(store.month)
  const rate = budget.usageRate
  if (rate > 100) {
    return {
      tone: 'danger',
      label: `${periodName}生活费已超支`,
      detail: `已用 ${rate.toFixed(1)}%，超出预算 ¥${formatMoney(Math.abs(budget.remainingAmount))}`,
      rate,
    }
  }
  if (rate >= 80) {
    return {
      tone: 'warning',
      label: `${periodName}生活费进入预警区`,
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
    if (!getToken() || route.name !== 'records') return
    void syncRouteFilters().catch(() => undefined)
  },
  { immediate: true },
)

function withActiveFilters(base: Record<string, string>): Record<string, string> {
  const query: Record<string, string> = { ...base }
  if (store.filters.categoryId !== undefined) {
    query.categoryId = String(store.filters.categoryId)
  }
  const keyword = store.filters.keyword.trim()
  if (keyword) {
    query.keyword = keyword
  }
  return query
}

function currentPeriodQuery(): Record<string, string> {
  if (store.filters.date) return { date: store.filters.date }
  if (store.filters.range) return { range: store.filters.range }
  const monthParam = queryValue(route.query.month)
  if (monthParam && MONTH_PATTERN.test(monthParam)) return { month: monthParam }
  return {}
}

function isSameQuery(next: Record<string, string>): boolean {
  const keys = ['month', 'date', 'range', 'categoryId', 'keyword'] as const
  return keys.every((key) => (queryValue(route.query[key]) ?? '') === (next[key] ?? ''))
}

function setRange(mode: RecordRange): void {
  void router
    .replace({ name: 'records', query: withActiveFilters({ range: mode }) })
    .catch(() => undefined)
}

function onDateFilterChange(value: string | number | Date | null): void {
  const date = typeof value === 'string' ? value : ''
  const base: Record<string, string> = date ? { date } : { month: store.month }
  void router
    .replace({ name: 'records', query: withActiveFilters(base) })
    .catch(() => undefined)
}

/** Element Plus 表格插槽擦除了行类型，数据源固定为 store.records */
function rowRecord(row: unknown): RecordItem {
  return row as RecordItem
}

function sourceClass(source: number): string {
  if (source === 1) return 'is-template'
  if (source === 2) return 'is-ai'
  if (source === 3) return 'is-import'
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

function openReceipt(record: RecordItem): void {
  if (!record.receiptPath) return
  receiptPreviewPath.value = record.receiptPath
  receiptPreviewTitle.value = `${record.remark || record.categoryName} · 消费凭证`
  receiptPreviewOpen.value = true
}

async function remove(record: RecordItem): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认将「${record.remark || record.categoryName}」移入回收站？移入后可在回收站恢复，且不再计入预算与统计。`,
      '移入回收站',
      { type: 'warning', confirmButtonText: '移入回收站', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await recordApi.remove(record.id)
    ElMessage.success('已移入回收站')
    if (store.records.length === 1 && store.page > 1) {
      store.page -= 1
    }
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
  const nextQuery = withActiveFilters(currentPeriodQuery())
  if (isSameQuery(nextQuery)) {
    void store.searchRecords().catch(() => undefined)
    return
  }
  const clearedAll = Object.keys(nextQuery).length === 0
  void router.replace({ name: 'records', query: nextQuery }).catch(() => undefined)
  if (clearedAll) {
    void store.searchRecords().catch(() => undefined)
  }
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
        <el-button @click="categoryManagerOpen = true">分类管理</el-button>
        <el-button class="trash-entry-btn" @click="trashDrawerOpen = true">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
            class="trash-entry-icon"
            aria-hidden="true"
          >
            <path d="M4 7h16" />
            <path d="M10 11v6M14 11v6" />
            <path d="M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12" />
            <path d="M9 7V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v3" />
          </svg>
          <span>回收站</span>
          <span v-if="store.trashTotal > 0" class="trash-entry-count">{{ store.trashTotal }}</span>
        </el-button>
        <el-button @click="importDialogOpen = true">批量导入</el-button>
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
            class="filter-keyword"
            placeholder="搜索备注，如：麻辣烫"
            clearable
            @keyup.enter="applyFilters"
            @clear="applyFilters"
          />
          <el-select
            v-model="store.filters.categoryId"
            class="filter-category"
            placeholder="全部分类"
            clearable
            filterable
            @change="applyFilters"
          >
            <el-option-group v-if="store.customExpenseCategories.length" label="自定义分类">
              <el-option
                v-for="item in store.customExpenseCategories"
                :key="item.id"
                :label="item.name"
                :value="item.id"
              />
            </el-option-group>
            <el-option-group label="系统分类">
              <el-option
                v-for="item in store.systemExpenseCategories"
                :key="item.id"
                :label="item.name"
                :value="item.id"
              />
            </el-option-group>
          </el-select>
          <el-date-picker
            v-model="store.filters.date"
            class="filter-date"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="指定日期"
            clearable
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
                <CategorySticker
                  :category-id="row.categoryId"
                  :category-name="row.categoryName"
                  :icon="row.categoryIcon"
                  :size="26"
                />
                {{ row.categoryName }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="112" align="right">
            <template #default="{ row }">
              <MoneyText :value="row.amount" sign="-" class="is-expense" />
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="200">
            <template #default="{ row }">
              <span class="remark-cell">
                <span class="remark-text" :class="{ muted: !row.remark }" :title="row.remark">
                  {{ row.remark || '—' }}
                </span>
                <span
                  v-if="row.moodTag"
                  class="record-mood-tag"
                  :class="{ 'is-impulse': row.moodTag === '冲动' }"
                >
                  {{ row.moodTag }}
                </span>
                <button
                  v-if="row.receiptPath"
                  type="button"
                  class="record-receipt-badge"
                  title="查看消费凭证大图"
                  @click="openReceipt(rowRecord(row))"
                >
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                    <rect x="3.5" y="4.5" width="17" height="15" rx="2.5" />
                    <circle cx="9" cy="10" r="1.4" />
                    <path d="m20.5 15.5-4.8-4.5-6.2 6" />
                  </svg>
                  凭证
                </button>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="82" align="center">
            <template #default="{ row }">
              <el-tag size="small" :class="['source-tag', sourceClass(row.source)]">
                {{ SOURCE_LABELS[row.source as 0 | 1 | 2 | 3] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="144" align="right">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link type="primary" @click="openEdit(rowRecord(row))">编辑</el-button>
                <span class="action-divider" aria-hidden="true" />
                <el-button link type="danger" @click="remove(rowRecord(row))">移入回收站</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-loading="store.recordsLoading" class="records-mobile-list">
        <template v-if="store.records.length">
          <article v-for="record in store.records" :key="record.id" class="record-card">
            <div class="record-card-head">
              <span class="category-cell">
                <CategorySticker
                  :category-id="record.categoryId"
                  :category-name="record.categoryName"
                  :icon="record.categoryIcon"
                  :size="26"
                />
                {{ record.categoryName }}
              </span>
              <MoneyText
                :value="record.amount"
                sign="-"
                class="is-expense record-card-amount"
              />
            </div>
            <p v-if="record.remark" class="record-card-remark">{{ record.remark }}</p>
            <div class="record-card-foot">
              <span class="record-card-date">{{ record.recordDate }}</span>
              <el-tag size="small" :class="['source-tag', sourceClass(record.source)]">
                {{ SOURCE_LABELS[record.source] }}
              </el-tag>
              <button
                v-if="record.receiptPath"
                type="button"
                class="record-receipt-badge"
                @click="openReceipt(record)"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                  <rect x="3.5" y="4.5" width="17" height="15" rx="2.5" />
                  <circle cx="9" cy="10" r="1.4" />
                  <path d="m20.5 15.5-4.8-4.5-6.2 6" />
                </svg>
                凭证
              </button>
              <span class="record-card-ops">
                <el-button link type="primary" @click="openEdit(record)">编辑</el-button>
                <span class="action-divider" aria-hidden="true" />
                <el-button link type="danger" @click="remove(record)">移入回收站</el-button>
              </span>
            </div>
          </article>
        </template>
        <p v-else class="records-mobile-empty">{{ emptyText }}</p>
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
    <RecordTrashDrawer v-model="trashDrawerOpen" />
    <RecordImportDialog v-model="importDialogOpen" />
    <CategoryManagerDialog v-model="categoryManagerOpen" />
    <ReceiptLightboxDialog
      v-model="receiptPreviewOpen"
      :receipt-path="receiptPreviewPath"
      :title="receiptPreviewTitle"
    />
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
  border-color: var(--butter-line);
  background: var(--warning-soft);
  color: var(--warning);
}

.records-budget-alert.is-danger {
  border-color: rgba(180, 83, 60, 0.34);
  background: var(--danger-soft);
  color: var(--danger);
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

.records-filters :deep(.filter-keyword) {
  width: 220px;
}

.records-filters :deep(.filter-category) {
  width: 140px;
}

.records-filters :deep(.filter-date) {
  width: 150px;
}

.records-mobile-list {
  display: none;
}

.record-card {
  padding: 13px 16px 12px;
  border-bottom: 1px solid var(--line-soft);
}

.record-card:last-child {
  border-bottom: 0;
}

.record-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.record-card-amount {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 600;
}

.record-card-remark {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-card-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--muted);
}

.record-card-ops {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.record-card-ops .el-button {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12.5px;
  font-weight: 500;
}

.records-mobile-empty {
  padding: 32px 16px;
  text-align: center;
  font-size: 12.5px;
  color: var(--muted);
}

@media (max-width: 720px) {
  .records-filters {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    width: 100%;
  }

  .records-filters .filter-keyword {
    grid-column: 1 / -1;
  }

  .records-filters :deep(.filter-keyword),
  .records-filters :deep(.filter-category),
  .records-filters :deep(.filter-date) {
    width: 100%;
  }

  .records-filters :deep(.el-button) {
    justify-self: start;
  }
}

@media (max-width: 560px) {
  .records-table-scroll {
    display: none;
  }

  .records-mobile-list {
    display: block;
  }

  .records-budget-alert {
    align-items: flex-start;
  }

  .records-budget-rate {
    display: none;
  }
}

@media (max-width: 380px) {
  .records-filters {
    grid-template-columns: 1fr;
  }

  .records-filters .filter-keyword {
    grid-column: auto;
  }
}

.remark-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
}

.remark-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-mood-tag {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-size: 10.5px;
  font-weight: 500;
  white-space: nowrap;
}

.record-mood-tag.is-impulse {
  background: var(--danger-soft);
  color: var(--danger);
}

.record-receipt-badge {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  flex-shrink: 0;
  padding: 1px 7px;
  border: 1px solid var(--butter-line);
  border-radius: 999px;
  background: var(--butter-soft);
  color: var(--butter-ink);
  font-family: inherit;
  font-size: 10.5px;
  font-weight: 600;
  line-height: 1.5;
  cursor: pointer;
  transition: border-color 0.15s ease, transform 0.15s ease;
}

.record-receipt-badge:hover {
  border-color: var(--butter-ink);
  transform: translateY(-1px);
}

.record-receipt-badge svg {
  width: 11px;
  height: 11px;
}

.trash-entry-icon {
  width: 14px;
  height: 14px;
  margin-right: 5px;
}

.trash-entry-count {
  margin-left: 6px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--butter-soft);
  border: 1px solid var(--butter-line);
  color: var(--butter-ink);
  font-size: 11px;
  font-weight: 600;
  line-height: 1.5;
  font-variant-numeric: tabular-nums;
}

.source-tag.is-import {
  border-color: var(--butter-line);
  background: var(--butter-soft);
  color: var(--butter-ink);
}
</style>

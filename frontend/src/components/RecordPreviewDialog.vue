<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { recordApi } from '@/api'
import type { RecordItem } from '@/types'
import RecordFormDialog from './RecordFormDialog.vue'
import MoneyText from './MoneyText.vue'
import CategorySticker from './CategorySticker.vue'

interface PreviewFilterParams {
  startDate: string
  endDate: string
  categoryId?: number
  excludeCategoryIds?: number[]
}

const props = defineProps<{
  title: string
  filterParams: PreviewFilterParams
}>()

const visible = defineModel<boolean>({ default: false })
const router = useRouter()
const records = ref<RecordItem[]>([])
const total = ref(0)
const loading = ref(false)
const recordOpen = ref(false)
let loadSeq = 0

const totalAmount = computed(() =>
  records.value.reduce((sum, record) => sum + record.amount, 0),
)

const defaultDate = computed(() =>
  props.filterParams.startDate === props.filterParams.endDate
    ? props.filterParams.startDate
    : undefined,
)

const emptyDescription = computed(() =>
  defaultDate.value ? `${defaultDate.value} 没有消费` : '该时间段暂无账单',
)

async function load(): Promise<void> {
  const seq = ++loadSeq
  loading.value = true
  try {
    const { excludeCategoryIds, ...apiParams } = props.filterParams
    const list = await recordApi.listAll(apiParams)
    if (seq !== loadSeq) return
    const filtered = excludeCategoryIds?.length
      ? list.filter((r) => !excludeCategoryIds.includes(r.categoryId))
      : list
    records.value = filtered
    total.value = filtered.length
  } catch {
    if (seq === loadSeq) {
      records.value = []
      total.value = 0
    }
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function openCreate(): void {
  visible.value = false
  recordOpen.value = true
}

function openDetail(): void {
  const query: Record<string, string> = {}
  if (props.filterParams.startDate === props.filterParams.endDate) {
    query.date = props.filterParams.startDate
  } else {
    query.month = props.filterParams.startDate.slice(0, 7)
  }
  if (props.filterParams.categoryId !== undefined) {
    query.categoryId = String(props.filterParams.categoryId)
  }
  visible.value = false
  void router.push({ name: 'records', query })
}

watch(visible, (open) => {
  if (!open) return
  records.value = []
  total.value = 0
  void load()
})
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="min(560px, 94vw)"
    class="record-preview-dialog"
  >
    <div v-loading="loading" class="preview-body">
      <div class="preview-summary">
        <div class="preview-summary-item">
          <span>共</span>
          <strong>{{ total }}</strong>
          <span>笔</span>
        </div>
        <div class="preview-summary-item is-amount">
          <span>累计金额</span>
          <strong><MoneyText :value="totalAmount" /></strong>
        </div>
      </div>

      <div v-if="!loading && !records.length" class="preview-empty">
        <el-empty :description="emptyDescription" :image-size="56">
          <el-button type="primary" @click="openCreate">记一笔</el-button>
        </el-empty>
      </div>

      <div v-else class="preview-list">
        <div class="preview-list-head">
          <span>日期</span>
          <span>分类</span>
          <span>备注</span>
          <span>金额</span>
        </div>
        <div v-for="item in records" :key="item.id" class="preview-row">
          <span class="preview-date" :title="item.recordDate">{{ item.recordDate.slice(5) }}</span>
          <span class="preview-category">
            <CategorySticker
              :category-id="item.categoryId"
              :category-name="item.categoryName"
              :size="22"
            />
            <span class="preview-category-name">{{ item.categoryName }}</span>
          </span>
          <span class="preview-remark" :title="item.remark">{{ item.remark || '—' }}</span>
          <MoneyText :value="item.amount" sign="-" class="preview-amount" />
        </div>
      </div>
    </div>

    <template #footer>
      <div class="preview-footer">
        <span class="muted small">筛选范围内全部账单</span>
        <div class="preview-footer-actions">
          <el-button @click="visible = false">关闭</el-button>
          <el-button type="primary" :disabled="loading" @click="openDetail">查看详细</el-button>
        </div>
      </div>
    </template>
  </el-dialog>

  <RecordFormDialog
    v-model="recordOpen"
    :default-date="defaultDate"
    :default-category-id="filterParams.categoryId"
  />
</template>

<style scoped>
.preview-body {
  min-height: 150px;
}

.preview-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  margin-bottom: 12px;
  background: var(--surface-soft);
  border: 1px solid var(--line-soft);
  border-radius: 10px;
}

.preview-summary-item {
  display: flex;
  align-items: baseline;
  gap: 5px;
  color: var(--muted);
  font-size: 12px;
}

.preview-summary-item strong {
  color: var(--ink);
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.preview-summary-item strong .money-symbol {
  font-size: 0.62em;
  opacity: 0.52;
}

.preview-list {
  max-height: 46vh;
  overflow-y: auto;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
}

.preview-list-head,
.preview-row {
  display: grid;
  grid-template-columns: 74px minmax(0, 118px) minmax(0, 1fr) 96px;
  gap: 10px;
  align-items: center;
}

.preview-list-head {
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 8px 12px;
  background: var(--surface);
  border-bottom: 1px solid var(--line-soft);
  font-size: 11px;
  color: var(--muted);
}

.preview-list-head span:last-child {
  text-align: right;
}

.preview-row {
  padding: 9px 12px;
  border-bottom: 1px solid var(--line-soft);
  font-size: 12px;
}

.preview-row:last-child {
  border-bottom: none;
}

.preview-date {
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.preview-category {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  color: var(--ink-soft);
}

.preview-category-name,
.preview-remark {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.preview-remark {
  color: var(--muted);
}

.preview-amount {
  justify-content: flex-end;
  text-align: right;
  font-weight: 500;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.preview-amount :deep(.money-symbol) {
  opacity: 0.5;
}

.preview-empty {
  padding: 16px 0;
}

.preview-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
}

.preview-footer-actions {
  display: flex;
  gap: 8px;
}

@media (max-width: 560px) {
  .preview-summary {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }

  .preview-list-head {
    display: none;
  }

  .preview-row {
    grid-template-columns: 44px minmax(0, 1fr) auto;
    grid-template-areas:
      'date category amount'
      'date remark remark';
    row-gap: 3px;
    padding: 10px 12px;
  }

  .preview-date {
    grid-area: date;
    align-self: start;
  }

  .preview-category {
    grid-area: category;
  }

  .preview-amount {
    grid-area: amount;
  }

  .preview-remark {
    grid-area: remark;
  }

  .preview-footer > .muted {
    display: none;
  }

  .preview-footer {
    justify-content: flex-end;
  }
}
</style>

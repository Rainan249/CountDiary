<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { RecordItem } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import CategorySticker from './CategorySticker.vue'
import MoneyText from './MoneyText.vue'
import ReceiptLightboxDialog from './ReceiptLightboxDialog.vue'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()

const items = ref<RecordItem[]>([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const busyId = ref<number | null>(null)
const clearing = ref(false)

const previewOpen = ref(false)
const previewPath = ref<string | null>(null)
const previewTitle = ref('消费凭证预览')
let loadSeq = 0

async function load(): Promise<void> {
  const seq = ++loadSeq
  loading.value = true
  try {
    const result = await recordApi.listTrash({ page: page.value, size })
    if (seq !== loadSeq) return
    items.value = result.list
    total.value = result.total
    store.trashTotal = result.total
  } catch {
    if (seq === loadSeq) {
      items.value = []
      total.value = 0
    }
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function openReceipt(item: RecordItem): void {
  if (!item.receiptPath) return
  previewPath.value = item.receiptPath
  previewTitle.value = `${item.remark || item.categoryName} · 消费凭证`
  previewOpen.value = true
}

async function restore(item: RecordItem): Promise<void> {
  busyId.value = item.id
  try {
    await recordApi.restore(item.id)
    ElMessage.success('账单已恢复')
    if (items.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await Promise.all([load(), store.refreshAll()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    busyId.value = null
  }
}

async function permanentDelete(item: RecordItem): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认彻底删除「${item.remark || item.categoryName}」？删除后将无法恢复，关联的消费凭证图片也会一并清理。`,
      '彻底删除账单',
      { type: 'warning', confirmButtonText: '彻底删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  busyId.value = item.id
  try {
    await recordApi.permanentDelete(item.id)
    ElMessage.success('已彻底删除')
    if (items.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await Promise.all([load(), store.refreshAll()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    busyId.value = null
  }
}

async function clearAll(): Promise<void> {
  if (total.value === 0) return
  try {
    await ElMessageBox.confirm(
      `确认清空回收站中的全部 ${total.value} 笔账单？清空后将无法恢复，所有关联消费凭证也将一并删除。`,
      '清空回收站',
      { type: 'warning', confirmButtonText: '确认清空', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  clearing.value = true
  try {
    await recordApi.clearTrash()
    ElMessage.success('回收站已清空')
    page.value = 1
    await Promise.all([load(), store.refreshAll()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    clearing.value = false
  }
}

function onPageChange(next: number): void {
  page.value = next
  void load()
}

watch(visible, (open) => {
  if (!open) return
  page.value = 1
  void load()
})
</script>

<template>
  <el-drawer
    v-model="visible"
    title="账单回收站"
    size="min(560px, 96vw)"
    class="trash-drawer"
  >
    <div class="trash-drawer-body">
      <div class="trash-head-bar">
        <div class="trash-head-copy">
          <strong>共 {{ total }} 笔已移入回收站</strong>
          <span>回收站内的账单不计入预算、统计与导出，可随时恢复</span>
        </div>
        <el-button
          type="danger"
          plain
          size="small"
          :disabled="total === 0 || clearing"
          :loading="clearing"
          @click="clearAll"
        >
          清空回收站
        </el-button>
      </div>

      <div v-loading="loading" class="trash-list-wrap">
        <div v-if="items.length" class="trash-list">
          <article v-for="item in items" :key="item.id" class="trash-item">
            <div class="trash-item-top">
              <div class="trash-item-cat">
                <CategorySticker
                  :category-id="item.categoryId"
                  :category-name="item.categoryName"
                  :icon="item.categoryIcon"
                  :size="28"
                />
                <div class="trash-item-info">
                  <span class="trash-item-title">
                    {{ item.categoryName }}
                    <button
                      v-if="item.receiptPath"
                      type="button"
                      class="receipt-chip"
                      @click="openReceipt(item)"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                        <rect x="3.5" y="4.5" width="17" height="15" rx="2.5" />
                        <circle cx="9" cy="10" r="1.4" />
                        <path d="m20.5 15.5-4.8-4.5-6.2 6" />
                      </svg>
                      凭证
                    </button>
                  </span>
                  <span class="trash-item-remark">{{ item.remark || '无备注' }}</span>
                </div>
              </div>
              <MoneyText :value="item.amount" sign="-" class="trash-item-amount" />
            </div>

            <div class="trash-item-foot">
              <span class="trash-item-meta">
                消费日 {{ item.recordDate }}
                <template v-if="item.deletedAt"> · 删除于 {{ item.deletedAt }}</template>
              </span>
              <div class="trash-item-actions">
                <el-button
                  link
                  type="primary"
                  :loading="busyId === item.id"
                  @click="restore(item)"
                >
                  恢复
                </el-button>
                <span class="action-divider" aria-hidden="true" />
                <el-button
                  link
                  type="danger"
                  :disabled="busyId === item.id"
                  @click="permanentDelete(item)"
                >
                  彻底删除
                </el-button>
              </div>
            </div>
          </article>
        </div>

        <div v-else-if="!loading" class="trash-empty">
          <el-empty description="回收站空空如也" :image-size="64" />
        </div>
      </div>

      <div v-if="total > size" class="trash-pagination">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :total="total"
          layout="prev, pager, next"
          background
          small
          @current-change="onPageChange"
        />
      </div>
    </div>
  </el-drawer>

  <ReceiptLightboxDialog
    v-model="previewOpen"
    :receipt-path="previewPath"
    :title="previewTitle"
  />
</template>

<style scoped>
.trash-drawer-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

.trash-head-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.trash-head-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.trash-head-copy strong {
  font-size: 13px;
  color: var(--ink);
}

.trash-head-copy span {
  font-size: 11.5px;
  color: var(--muted);
}

.trash-list-wrap {
  flex: 1;
  min-height: 220px;
  overflow-y: auto;
}

.trash-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.trash-item {
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface);
  transition: border-color 0.16s ease;
}

.trash-item:hover {
  border-color: var(--line);
}

.trash-item-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.trash-item-cat {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-width: 0;
}

.trash-item-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.trash-item-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.trash-item-remark {
  font-size: 12px;
  color: var(--muted);
  word-break: break-word;
}

.trash-item-amount {
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
}

.trash-item-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--line-soft);
}

.trash-item-meta {
  font-size: 11px;
  color: var(--muted-soft);
  font-variant-numeric: tabular-nums;
}

.trash-item-actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.trash-item-actions .el-button {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
}

.receipt-chip {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  border: 1px solid var(--butter-line);
  border-radius: 999px;
  background: var(--butter-soft);
  color: var(--butter-ink);
  font-family: inherit;
  font-size: 10.5px;
  font-weight: 600;
  cursor: pointer;
}

.receipt-chip svg {
  width: 11px;
  height: 11px;
}

.trash-empty {
  padding: 36px 0;
}

.trash-pagination {
  display: flex;
  justify-content: flex-end;
  padding-top: 4px;
}
</style>

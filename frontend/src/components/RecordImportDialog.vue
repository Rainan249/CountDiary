<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { RecordImportResult } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'

const MAX_BYTES = 5 * 1024 * 1024
const EXCEL_EXT_PATTERN = /\.(xlsx|xls)$/i

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()

const fileInputRef = ref<HTMLInputElement | null>(null)
const selectedFile = ref<File | null>(null)
const dragOver = ref(false)
const downloading = ref(false)
const importing = ref(false)
const importResult = ref<RecordImportResult | null>(null)

const fileSizeText = computed(() => {
  if (!selectedFile.value) return ''
  const kb = selectedFile.value.size / 1024
  return kb >= 1024 ? `${(kb / 1024).toFixed(2)} MB` : `${kb.toFixed(1)} KB`
})

function resetState(): void {
  selectedFile.value = null
  dragOver.value = false
  importResult.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
}

function acceptFile(file: File | undefined): void {
  if (!file) return
  if (!EXCEL_EXT_PATTERN.test(file.name)) {
    ElMessage.warning('仅支持 .xlsx 或 .xls 格式的 Excel 文件')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('所选文件为空，请重新选择')
    return
  }
  if (file.size > MAX_BYTES) {
    ElMessage.warning('文件大小不能超过 5MB')
    return
  }
  selectedFile.value = file
  importResult.value = null
}

function triggerPick(): void {
  if (importing.value) return
  fileInputRef.value?.click()
}

function onInputChange(event: Event): void {
  const input = event.target as HTMLInputElement
  acceptFile(input.files?.[0])
  input.value = ''
}

function onDrop(event: DragEvent): void {
  dragOver.value = false
  if (importing.value) return
  acceptFile(event.dataTransfer?.files?.[0])
}

async function downloadTemplate(): Promise<void> {
  downloading.value = true
  try {
    await recordApi.downloadImportTemplate()
    ElMessage.success('导入模板已开始下载')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    downloading.value = false
  }
}

async function startImport(): Promise<void> {
  if (!selectedFile.value || importing.value) return
  importing.value = true
  importResult.value = null
  try {
    const result = await recordApi.importRecords(selectedFile.value)
    importResult.value = result
    if (result.success) {
      ElMessage.success(`批量导入成功，共入库 ${result.importedCount} 笔支出账单`)
      visible.value = false
      await store.refreshAll()
    } else {
      ElMessage.warning(`检测到 ${result.errorCount} 行格式有误，整批未入库，请按提示修正`)
    }
  } catch {
    // 文件级错误提示由全局响应拦截器统一弹出
  } finally {
    importing.value = false
  }
}

watch(visible, (open) => {
  if (open) resetState()
})
</script>

<template>
  <el-dialog
    v-model="visible"
    title="Excel 批量导入账单"
    width="min(620px, 95vw)"
    :close-on-click-modal="!importing"
    class="record-import-dialog"
  >
    <div class="ri-body">
      <div class="ri-template-bar">
        <div class="ri-template-copy">
          <strong>第一步：下载标准模板并填写消费记录</strong>
          <span>支持系统支出分类与您的自定义支出分类；单次最多 2000 行，任一行有误将整批拦截不入库</span>
        </div>
        <el-button size="small" :loading="downloading" @click="downloadTemplate">
          下载导入模板
        </el-button>
      </div>

      <input
        ref="fileInputRef"
        type="file"
        accept=".xlsx,.xls,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,application/vnd.ms-excel"
        class="ri-file-input"
        @change="onInputChange"
      />

      <div
        class="ri-dropzone"
        :class="{ 'is-dragover': dragOver, 'has-file': Boolean(selectedFile) }"
        @click="triggerPick"
        @dragenter.prevent="dragOver = true"
        @dragover.prevent="dragOver = true"
        @dragleave.prevent="dragOver = false"
        @drop.prevent="onDrop"
      >
        <div class="ri-dropzone-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
            <path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8Z" />
            <path d="M14 3v5h5" />
            <path d="M12 17v-6" />
            <path d="m9.5 13.5 2.5-2.5 2.5 2.5" />
          </svg>
        </div>

        <template v-if="selectedFile">
          <strong class="ri-filename">{{ selectedFile.name }}</strong>
          <p class="ri-drop-hint">{{ fileSizeText }} · 点击或拖入新文件可替换</p>
        </template>
        <template v-else>
          <strong>点击选择或将 Excel 文件拖到此处</strong>
          <p class="ri-drop-hint">支持 .xlsx / .xls，文件大小不超过 5MB</p>
        </template>
      </div>

      <div v-if="importResult && !importResult.success" class="ri-errors-box">
        <div class="ri-errors-head">
          <strong>
            共解析 {{ importResult.totalRows }} 行，发现 {{ importResult.errorCount }} 行错误（整批未入库）
          </strong>
          <span v-if="importResult.errorCount > importResult.errors.length">
            仅展示前 {{ importResult.errors.length }} 条错误
          </span>
        </div>
        <div class="ri-errors-table-wrap">
          <el-table :data="importResult.errors" max-height="230" size="small" class="ri-errors-table">
            <el-table-column label="Excel 行号" width="98" align="center">
              <template #default="{ row }">
                <span class="ri-row-pill">第 {{ row.rowNum }} 行</span>
              </template>
            </el-table-column>
            <el-table-column label="错误原因" prop="reason" min-width="260" />
          </el-table>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button :disabled="importing" @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :disabled="!selectedFile"
        :loading="importing"
        @click="startImport"
      >
        {{ importing ? '校验并导入中…' : '开始导入' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.ri-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.ri-template-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.ri-template-copy {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.ri-template-copy strong {
  font-size: 13px;
  color: var(--ink);
}

.ri-template-copy span {
  font-size: 11.5px;
  color: var(--muted);
  line-height: 1.45;
}

.ri-file-input {
  display: none;
}

.ri-dropzone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 26px 18px;
  border: 1.5px dashed var(--line);
  border-radius: 12px;
  background: var(--surface-soft);
  text-align: center;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease;
}

.ri-dropzone:hover,
.ri-dropzone.is-dragover {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.ri-dropzone.has-file {
  border-style: solid;
  border-color: var(--brand-line);
  background: var(--surface);
}

.ri-dropzone-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--brand);
  background: var(--brand-soft);
  border: 1px solid var(--brand-line);
  margin-bottom: 2px;
}

.ri-dropzone-icon svg {
  width: 20px;
  height: 20px;
}

.ri-dropzone strong {
  font-size: 13.5px;
  color: var(--ink);
}

.ri-filename {
  word-break: break-all;
}

.ri-drop-hint {
  font-size: 11.5px;
  color: var(--muted);
}

.ri-errors-box {
  border: 1px solid rgba(180, 83, 60, 0.34);
  border-radius: 10px;
  overflow: hidden;
  background: var(--surface);
}

.ri-errors-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 12px;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12px;
}

.ri-errors-head span {
  font-size: 11px;
  opacity: 0.85;
}

.ri-errors-table-wrap {
  width: 100%;
}

.ri-errors-table {
  width: 100%;
  --el-table-header-bg-color: var(--surface-soft);
  --el-table-bg-color: var(--surface);
  --el-table-tr-bg-color: var(--surface);
}

.ri-row-pill {
  display: inline-flex;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 11px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
</style>

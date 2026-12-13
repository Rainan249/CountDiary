<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { RecordItem, RecordPayload } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { todayStr } from '@/utils/date'
import { useReceiptImage, validateReceiptFile } from '@/utils/receipt'
import ReceiptLightboxDialog from './ReceiptLightboxDialog.vue'
import CategoryManagerDialog from './CategoryManagerDialog.vue'
import CategorySticker from './CategorySticker.vue'

const props = defineProps<{
  record?: RecordItem | null
  defaultDate?: string
  defaultCategoryId?: number
}>()

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const formRef = ref<FormInstance>()
const fileInputRef = ref<HTMLInputElement | null>(null)
const submitting = ref(false)
const uploadingReceipt = ref(false)
const lightboxOpen = ref(false)
const categoryManagerOpen = ref(false)

const MOOD_TAGS = ['刚需', '社交', '犒劳', '冲动'] as const

const form = reactive<{
  categoryId?: number
  amount?: number
  recordDate: string
  remark: string
  moodTag: string
  receiptPath: string | null
}>({
  categoryId: undefined,
  amount: undefined,
  recordDate: todayStr(),
  remark: '',
  moodTag: '',
  receiptPath: null,
})

const receiptPathRef = computed(() => form.receiptPath)
const {
  objectUrl: receiptThumbUrl,
  loading: receiptLoading,
  error: receiptLoadError,
} = useReceiptImage(receiptPathRef, visible)

const rules: FormRules = {
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  amount: [
    { required: true, message: '请输入金额', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (typeof value !== 'number' || value <= 0) callback(new Error('金额必须大于 0'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
  recordDate: [{ required: true, message: '请选择消费日期', trigger: 'change' }],
}

const editingId = computed(() => props.record?.id ?? null)
const dialogTitle = computed(() => (editingId.value === null ? '记一笔消费' : '编辑消费'))

function initForm(): void {
  if (props.record) {
    form.categoryId = props.record.categoryId
    form.amount = props.record.amount
    form.recordDate = props.record.recordDate
    form.remark = props.record.remark
    form.moodTag = props.record.moodTag ?? ''
    form.receiptPath = props.record.receiptPath ?? null
    return
  }
  form.categoryId = props.defaultCategoryId
  form.amount = 12
  form.recordDate = props.defaultDate ?? todayStr()
  form.remark = ''
  form.moodTag = ''
  form.receiptPath = null
}

function toggleMoodTag(tag: string): void {
  form.moodTag = form.moodTag === tag ? '' : tag
}

function triggerReceiptPick(): void {
  if (uploadingReceipt.value) return
  fileInputRef.value?.click()
}

async function onReceiptFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return

  const invalidReason = validateReceiptFile(file)
  if (invalidReason) {
    ElMessage.warning(invalidReason)
    return
  }

  uploadingReceipt.value = true
  try {
    const result = await recordApi.uploadReceipt(file)
    form.receiptPath = result.receiptPath
    ElMessage.success('消费凭证已上传')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    uploadingReceipt.value = false
  }
}

function removeReceipt(): void {
  form.receiptPath = null
}

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || form.amount === undefined || form.categoryId === undefined) return

  const payload: RecordPayload = {
    categoryId: form.categoryId,
    amount: form.amount,
    recordDate: form.recordDate,
    remark: form.remark.trim(),
    moodTag: form.moodTag || undefined,
    receiptPath: form.receiptPath,
  }

  submitting.value = true
  try {
    if (editingId.value === null) {
      await recordApi.create(payload)
      ElMessage.success('记账成功')
    } else {
      await recordApi.update(editingId.value, payload)
      ElMessage.success('账单已更新')
    }
    visible.value = false
    await store.refreshAll()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

watch(visible, (open) => {
  if (open) {
    initForm()
    void nextTick(() => formRef.value?.clearValidate())
  }
})

watch(
  () => props.record,
  () => {
    if (visible.value) {
      initForm()
      void nextTick(() => formRef.value?.clearValidate())
    }
  },
)
</script>

<template>
  <el-dialog v-model="visible" :title="dialogTitle" width="min(460px, 94vw)">
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item prop="categoryId">
        <template #label>
          <div class="category-label-row">
            <span>消费分类</span>
            <button type="button" class="category-manage-link" @click="categoryManagerOpen = true">
              管理自定义分类
            </button>
          </div>
        </template>
        <el-select v-model="form.categoryId" placeholder="选择分类" filterable style="width: 100%">
          <el-option-group v-if="store.customExpenseCategories.length" label="自定义分类">
            <el-option
              v-for="item in store.customExpenseCategories"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            >
              <span class="category-cell">
                <CategorySticker :icon="item.icon" :category-name="item.name" :size="20" />
                <span>{{ item.name }}</span>
                <span class="custom-opt-tag">自定义</span>
              </span>
            </el-option>
          </el-option-group>
          <el-option-group label="系统分类">
            <el-option
              v-for="item in store.systemExpenseCategories"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            >
              <span class="category-cell">
                <CategorySticker :category-id="item.id" :icon="item.icon" :category-name="item.name" :size="20" />
                <span>{{ item.name }}</span>
              </span>
            </el-option>
          </el-option-group>
        </el-select>
      </el-form-item>
      <div class="form-row">
        <el-form-item label="金额（元）" prop="amount">
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :max="99999999.99"
            :precision="2"
            :step="1"
            style="width: 170px"
          />
        </el-form-item>
        <el-form-item label="消费日期" prop="recordDate">
          <el-date-picker
            v-model="form.recordDate"
            type="date"
            value-format="YYYY-MM-DD"
            :clearable="false"
            style="width: 170px"
          />
        </el-form-item>
      </div>
      <el-form-item label="备注">
        <el-input
          v-model="form.remark"
          maxlength="200"
          show-word-limit
          placeholder="例如：二食堂麻辣烫"
        />
      </el-form-item>
      <el-form-item label="消费标签（可选）">
        <div class="mood-tag-row">
          <button
            v-for="tag in MOOD_TAGS"
            :key="tag"
            type="button"
            class="mood-tag-pill"
            :class="[{ 'is-active': form.moodTag === tag }, tag === '冲动' ? 'is-impulse' : '']"
            @click="toggleMoodTag(tag)"
          >
            {{ tag }}
          </button>
        </div>
      </el-form-item>
      <el-form-item label="消费凭证（可选）">
        <input
          ref="fileInputRef"
          type="file"
          accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
          class="receipt-file-input"
          @change="onReceiptFileChange"
        />
        <div v-if="form.receiptPath" class="receipt-preview-card">
          <button
            type="button"
            class="receipt-thumb-btn"
            :disabled="!receiptThumbUrl"
            title="点击查看大图"
            @click="lightboxOpen = true"
          >
            <img v-if="receiptThumbUrl" :src="receiptThumbUrl" alt="消费凭证缩略图" />
            <span v-else-if="receiptLoading" class="receipt-thumb-state">加载中…</span>
            <span v-else-if="receiptLoadError" class="receipt-thumb-state">加载失败</span>
            <span v-else class="receipt-thumb-state">凭证</span>
          </button>
          <div class="receipt-preview-meta">
            <strong>已附消费凭证</strong>
            <span>点击缩略图可查看大图</span>
            <div class="receipt-preview-ops">
              <el-button link type="primary" :disabled="!receiptThumbUrl" @click="lightboxOpen = true">
                查看大图
              </el-button>
              <el-button link type="primary" :loading="uploadingReceipt" @click="triggerReceiptPick">
                替换图片
              </el-button>
              <el-button link type="danger" :disabled="uploadingReceipt" @click="removeReceipt">
                移除
              </el-button>
            </div>
          </div>
        </div>
        <button
          v-else
          type="button"
          class="receipt-upload-zone"
          :disabled="uploadingReceipt"
          @click="triggerReceiptPick"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
            <rect x="3.5" y="4.5" width="17" height="15" rx="2.5" />
            <circle cx="9" cy="10" r="1.4" />
            <path d="m20.5 15.5-4.8-4.5-6.2 6" />
          </svg>
          <span>{{ uploadingReceipt ? '正在上传凭证…' : '上传消费凭证图片（JPG / PNG / WEBP，≤ 5MB）' }}</span>
        </button>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="uploadingReceipt" @click="submit">
        保存
      </el-button>
    </template>
  </el-dialog>

  <ReceiptLightboxDialog
    v-model="lightboxOpen"
    :receipt-path="form.receiptPath"
    title="消费凭证大图"
  />

  <CategoryManagerDialog v-model="categoryManagerOpen" />
</template>

<style scoped>
.category-label-row {
  width: 100%;
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.category-manage-link {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--brand);
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
}

.category-manage-link:hover {
  color: var(--brand-dark);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.custom-opt-tag {
  margin-left: auto;
  padding: 0 6px;
  border-radius: 999px;
  border: 1px solid var(--butter-line);
  background: var(--butter-soft);
  color: var(--butter-ink);
  font-size: 10px;
  font-weight: 600;
  line-height: 1.6;
}

.mood-tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.mood-tag-pill {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s ease;
}

.mood-tag-pill:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.mood-tag-pill.is-active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}

.mood-tag-pill.is-impulse.is-active {
  border-color: rgba(180, 83, 60, 0.34);
  background: var(--danger-soft);
  color: var(--danger);
}

.receipt-file-input {
  display: none;
}

.receipt-upload-zone {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 13px 14px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  background: var(--surface-soft);
  color: var(--muted);
  font-family: inherit;
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease, background 0.16s ease;
}

.receipt-upload-zone:hover:not(:disabled) {
  border-color: var(--brand);
  color: var(--brand-dark);
  background: var(--brand-soft);
}

.receipt-upload-zone:disabled {
  opacity: 0.65;
  cursor: wait;
}

.receipt-upload-zone svg {
  width: 17px;
  height: 17px;
  flex-shrink: 0;
}

.receipt-preview-card {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.receipt-thumb-btn {
  width: 60px;
  height: 60px;
  flex-shrink: 0;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 8px;
  overflow: hidden;
  background: var(--surface);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.receipt-thumb-btn img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.receipt-thumb-state {
  font-size: 10.5px;
  color: var(--muted);
}

.receipt-preview-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.receipt-preview-meta strong {
  font-size: 12.5px;
  color: var(--ink);
  line-height: 1.3;
}

.receipt-preview-meta span {
  font-size: 11px;
  color: var(--muted-soft);
  line-height: 1.3;
}

.receipt-preview-ops {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 4px;
}

.receipt-preview-ops .el-button {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
}
</style>

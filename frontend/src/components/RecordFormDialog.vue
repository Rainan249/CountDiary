<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { RecordItem, RecordPayload } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { todayStr } from '@/utils/date'

const props = defineProps<{
  record?: RecordItem | null
  defaultDate?: string
  defaultCategoryId?: number
}>()

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)

const MOOD_TAGS = ['刚需', '社交', '犒劳', '冲动'] as const

const form = reactive<{
  categoryId?: number
  amount?: number
  recordDate: string
  remark: string
  moodTag: string
}>({
  categoryId: undefined,
  amount: undefined,
  recordDate: todayStr(),
  remark: '',
  moodTag: '',
})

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
    return
  }
  form.categoryId = props.defaultCategoryId
  form.amount = 12
  form.recordDate = props.defaultDate ?? todayStr()
  form.remark = ''
  form.moodTag = ''
}

function toggleMoodTag(tag: string): void {
  form.moodTag = form.moodTag === tag ? '' : tag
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
      <el-form-item label="消费分类" prop="categoryId">
        <el-select v-model="form.categoryId" placeholder="选择分类" filterable style="width: 100%">
          <el-option
            v-for="item in store.expenseCategories"
            :key="item.id"
            :label="item.name"
            :value="item.id"
          >
            <span class="category-cell">
              <span class="dot" :style="{ background: item.color }" />
              {{ item.name }}
            </span>
          </el-option>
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
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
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
</style>

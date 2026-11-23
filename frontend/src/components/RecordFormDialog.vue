<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { RecordItem, RecordPayload, RecordType } from '@/types'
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

const form = reactive<{
  type: RecordType
  categoryId?: number
  amount?: number
  recordDate: string
  remark: string
}>({
  type: 1,
  categoryId: undefined,
  amount: undefined,
  recordDate: todayStr(),
  remark: '',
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

const formCategories = computed(() =>
  form.type === 1 ? store.expenseCategories : store.incomeCategories,
)

const editingId = computed(() => props.record?.id ?? null)
const dialogTitle = computed(() => (editingId.value === null ? '新增账单' : '编辑账单'))

function initForm(): void {
  if (props.record) {
    form.type = props.record.type
    form.categoryId = props.record.categoryId
    form.amount = props.record.amount
    form.recordDate = props.record.recordDate
    form.remark = props.record.remark
    return
  }
  form.type = 1
  form.categoryId = props.defaultCategoryId
  form.amount = 12
  form.recordDate = props.defaultDate ?? todayStr()
  form.remark = ''
}

function onTypeChange(): void {
  const matched = formCategories.value.some((item) => item.id === form.categoryId)
  if (!matched) form.categoryId = undefined
}

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || form.amount === undefined || form.categoryId === undefined) return

  const payload: RecordPayload = {
    categoryId: form.categoryId,
    type: form.type,
    amount: form.amount,
    recordDate: form.recordDate,
    remark: form.remark.trim(),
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
  if (open) initForm()
})

watch(
  () => props.record,
  () => {
    if (visible.value) initForm()
  },
)
</script>

<template>
  <el-dialog v-model="visible" :title="dialogTitle" width="min(460px, 94vw)">
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="收支类型">
        <el-radio-group v-model="form.type" @change="onTypeChange">
          <el-radio-button :value="1">支出</el-radio-button>
          <el-radio-button :value="2">收入</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="分类" prop="categoryId">
        <el-select v-model="form.categoryId" placeholder="选择分类" filterable style="width: 100%">
          <el-option
            v-for="item in formCategories"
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
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

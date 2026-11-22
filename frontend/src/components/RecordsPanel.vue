<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { RecordItem, RecordPayload, RecordType } from '@/types'
import { recordApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { todayStr } from '@/utils/date'
import { formatMoney, SOURCE_LABELS, SOURCE_TAG_TYPES } from '@/utils/format'

const store = useLedgerStore()
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const exporting = ref(false)
const formRef = ref<FormInstance>()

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

const dialogTitle = computed(() => (editingId.value === null ? '新增账单' : '编辑账单'))

/** Element Plus 表格插槽擦除了行类型，数据源固定为 store.records */
function rowRecord(row: unknown): RecordItem {
  return row as RecordItem
}

function onTypeChange(): void {
  const matched = formCategories.value.some((item) => item.id === form.categoryId)
  if (!matched) form.categoryId = undefined
}

function openCreate(): void {
  editingId.value = null
  form.type = 1
  form.categoryId = undefined
  form.amount = 12
  form.recordDate = todayStr()
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(record: RecordItem): void {
  editingId.value = record.id
  form.type = record.type
  form.categoryId = record.categoryId
  form.amount = record.amount
  form.recordDate = record.recordDate
  form.remark = record.remark
  dialogVisible.value = true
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
    dialogVisible.value = false
    await store.refreshAll()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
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

function changeTypeFilter(): void {
  store.filters.categoryId = undefined
  applyFilters()
}

function resetFilters(): void {
  void store.resetFilters().catch(() => undefined)
}

function changePage(value: number): void {
  void store.changePage(value).catch(() => undefined)
}
</script>

<template>
  <div class="records-panel">
    <div class="records-toolbar">
      <div class="records-filters">
        <el-input
          v-model="store.filters.keyword"
          placeholder="搜索备注，如：麻辣烫"
          clearable
          style="width: 190px"
          @keyup.enter="applyFilters"
          @clear="applyFilters"
        />
        <el-select
          v-model="store.filters.type"
          placeholder="收支类型"
          clearable
          style="width: 110px"
          @change="changeTypeFilter"
        >
          <el-option label="支出" :value="1" />
          <el-option label="收入" :value="2" />
        </el-select>
        <el-select
          v-model="store.filters.categoryId"
          placeholder="全部分类"
          clearable
          filterable
          style="width: 130px"
          @change="applyFilters"
        >
          <el-option-group label="支出">
            <el-option
              v-for="item in store.expenseCategories"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-option-group>
          <el-option-group label="收入">
            <el-option
              v-for="item in store.incomeCategories"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-option-group>
        </el-select>
        <el-button @click="resetFilters">重置</el-button>
      </div>
      <div class="records-actions">
        <el-button :loading="exporting" @click="exportExcel">导出 Excel</el-button>
        <el-button type="primary" @click="openCreate">记一笔</el-button>
      </div>
    </div>

    <div class="records-table-scroll">
      <el-table
        v-loading="store.recordsLoading"
        :data="store.records"
        class="records-table"
        empty-text="本月还没有账单，点右上角“记一笔”开始"
      >
      <el-table-column prop="recordDate" label="日期" width="112" />
      <el-table-column label="分类" min-width="120">
        <template #default="{ row }">
          <span class="category-cell">
            <span class="dot" :style="{ background: row.categoryColor }" />
            {{ row.categoryName }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="120" align="right">
        <template #default="{ row }">
          <span :class="['money', row.type === 1 ? 'is-expense' : 'is-income']">
            {{ row.type === 1 ? '-' : '+' }}¥{{ formatMoney(row.amount) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          <span :class="{ muted: !row.remark }">{{ row.remark || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="来源" width="82" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain" :type="SOURCE_TAG_TYPES[row.source as 0 | 1 | 2]">
            {{ SOURCE_LABELS[row.source as 0 | 1 | 2] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="110" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(rowRecord(row))">编辑</el-button>
          <el-button link type="danger" @click="remove(rowRecord(row))">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="460px">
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
              style="width: 180px"
            />
          </el-form-item>
          <el-form-item label="消费日期" prop="recordDate">
            <el-date-picker
              v-model="form.recordDate"
              type="date"
              value-format="YYYY-MM-DD"
              :clearable="false"
              style="width: 180px"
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
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

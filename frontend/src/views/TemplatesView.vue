<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { RecurringTemplate, TemplatePayload } from '@/types'
import { templateApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import MoneyText from '@/components/MoneyText.vue'
import CategorySticker from '@/components/CategorySticker.vue'

const store = useLedgerStore()
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const actingId = ref<number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive<{
  categoryId?: number
  title: string
  amount?: number
  billingDay: number
  autoGenerate: boolean
  remark: string
}>({
  categoryId: undefined,
  title: '',
  amount: undefined,
  billingDay: 1,
  autoGenerate: true,
  remark: '',
})

const rules: FormRules = {
  title: [
    { required: true, message: '请输入固定支出名称', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) callback(new Error('固定支出名称不能为空白字符'))
        else if (trimmed.length > 50) callback(new Error('名称最多 50 个字符'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
  categoryId: [{ required: true, message: '请选择支出分类', trigger: 'change' }],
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
  billingDay: [
    { required: true, message: '请输入每月扣款日', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (typeof value !== 'number' || !Number.isInteger(value) || value < 1 || value > 31) {
          callback(new Error('扣款日需为 1-31 的整数'))
        } else {
          callback()
        }
      },
      trigger: ['blur', 'change'],
    },
  ],
}

const expenseCategories = computed(() => store.expenseCategories)
const dialogTitle = computed(() => (editingId.value === null ? '新增固定支出' : '编辑固定支出'))

function openCreate(): void {
  editingId.value = null
  form.categoryId = undefined
  form.title = ''
  form.amount = undefined
  form.billingDay = 1
  form.autoGenerate = true
  form.remark = ''
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(item: RecurringTemplate): void {
  editingId.value = item.id
  form.categoryId = item.categoryId
  form.title = item.title
  form.amount = item.amount
  form.billingDay = item.billingDay
  form.autoGenerate = item.autoGenerate === 1
  form.remark = item.remark
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || form.categoryId === undefined || form.amount === undefined) return

  const payload: TemplatePayload = {
    categoryId: form.categoryId,
    title: form.title.trim(),
    amount: form.amount,
    billingDay: form.billingDay,
    autoGenerate: form.autoGenerate ? 1 : 0,
    remark: form.remark.trim(),
  }

  submitting.value = true
  try {
    if (editingId.value === null) {
      await templateApi.create(payload)
      ElMessage.success('固定支出已创建')
    } else {
      await templateApi.update(editingId.value, payload)
      ElMessage.success('固定支出已更新')
    }
    dialogVisible.value = false
    await store.loadTemplates()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

async function trigger(templateId: number): Promise<void> {
  actingId.value = templateId
  try {
    await store.triggerTemplate(templateId)
    ElMessage.success('已生成一笔账单')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    actingId.value = null
  }
}

async function remove(templateId: number, title: string): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除固定支出「${title}」？`, '删除模板', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await store.removeTemplate(templateId)
    ElMessage.success('已删除')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>固定支出</h1>
        <p>管理校园网、话费、会员等周期性账单，到期一键入账</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">新增固定支出</el-button>
      </div>
    </header>

    <div v-loading="store.templatesLoading" class="template-grid">
      <article v-for="item in store.templates" :key="item.id" class="card template-card">
        <div class="template-card-head">
          <div>
            <p class="template-title">{{ item.title }}</p>
            <div class="template-sub">
              <CategorySticker
                :category-id="item.categoryId"
                :category-name="item.categoryName"
                :size="22"
              />
              <span>{{ item.categoryName }}</span>
              <span v-if="item.autoGenerate === 1" class="template-auto">自动入账</span>
            </div>
          </div>
          <el-tag size="small" effect="plain">{{ item.billingDay }} 日</el-tag>
        </div>

        <p class="template-amount"><MoneyText :value="item.amount" /></p>

        <div class="template-meta">
          <span>每月 <strong>{{ item.billingDay }}</strong> 日扣款</span>
          <span>
            最近入账
            <strong>{{ item.lastGeneratedMonth ?? '尚未生成' }}</strong>
          </span>
        </div>

        <div class="template-card-actions">
          <el-button
            type="primary"
            plain
            size="small"
            :loading="actingId === item.id"
            @click="trigger(item.id)"
          >
            立即入账
          </el-button>
          <div class="template-card-links">
            <el-button link type="primary" @click="openEdit(item)">编辑</el-button>
            <span class="action-divider" aria-hidden="true" />
            <el-button link type="danger" @click="remove(item.id, item.title)">删除</el-button>
          </div>
        </div>
      </article>

      <div v-if="!store.templates.length && !store.templatesLoading" class="card template-empty-card">
        <el-empty description="还没有固定支出模板，先添加一笔校园网月租吧">
          <el-button type="primary" @click="openCreate">新增固定支出</el-button>
        </el-empty>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(440px, 94vw)">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="名称" prop="title">
          <el-input v-model="form.title" maxlength="50" placeholder="例如：校园网月租" />
        </el-form-item>
        <el-form-item label="分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="选择支出分类" style="width: 100%">
            <el-option-group v-if="store.customExpenseCategories.length" label="自定义分类">
              <el-option
                v-for="item in store.customExpenseCategories"
                :key="item.id"
                :label="item.name"
                :value="item.id"
              >
                <span class="category-cell">
                  <span class="dot" :style="{ background: item.color }" />
                  {{ item.name }}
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
                  <span class="dot" :style="{ background: item.color }" />
                  {{ item.name }}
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
              :step="10"
              style="width: 160px"
            />
          </el-form-item>
          <el-form-item label="每月扣款日" prop="billingDay">
            <el-input-number
              v-model="form.billingDay"
              :min="1"
              :max="31"
              :precision="0"
              :step-strictly="true"
              style="width: 160px"
            />
          </el-form-item>
        </div>
        <el-form-item label="自动生成账单">
          <el-switch v-model="form.autoGenerate" active-text="开启" inactive-text="仅手动" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="200" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

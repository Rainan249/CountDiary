<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { TemplatePayload } from '@/types'
import { templateApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'

const store = useLedgerStore()
const dialogVisible = ref(false)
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
  title: [{ required: true, message: '请输入固定支出名称', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择支出分类', trigger: 'change' }],
  amount: [{ required: true, message: '请输入金额', trigger: 'blur' }],
}

const expenseCategories = computed(() => store.expenseCategories)

function openCreate(): void {
  form.categoryId = undefined
  form.title = ''
  form.amount = undefined
  form.billingDay = 1
  form.autoGenerate = true
  form.remark = ''
  dialogVisible.value = true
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
    await templateApi.create(payload)
    ElMessage.success('固定支出已创建')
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
  <div class="templates-panel">
    <div class="templates-head">
      <span class="muted small">{{ store.templates.length }} 个固定支出</span>
      <el-button link type="primary" @click="openCreate">新增</el-button>
    </div>

    <div v-loading="store.templatesLoading" class="template-list">
      <div v-for="item in store.templates" :key="item.id" class="template-item">
        <div class="template-main">
          <span class="dot" :style="{ background: item.categoryColor }" />
          <div class="template-text">
            <p class="template-title">{{ item.title }}</p>
            <p class="muted small">
              每月 {{ item.billingDay }} 日，{{ item.categoryName }}
              <span v-if="item.autoGenerate === 1" class="template-auto">自动</span>
            </p>
          </div>
        </div>
        <div class="template-side">
          <span class="template-amount">¥{{ formatMoney(item.amount) }}</span>
          <div class="template-actions">
            <el-button
              link
              type="primary"
              :loading="actingId === item.id"
              @click="trigger(item.id)"
            >
              入账
            </el-button>
            <el-button link type="danger" @click="remove(item.id, item.title)">删除</el-button>
          </div>
        </div>
      </div>
      <el-empty
        v-if="!store.templates.length && !store.templatesLoading"
        description="还没有固定支出模板"
        :image-size="60"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="新增固定支出" width="440px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="名称" prop="title">
          <el-input v-model="form.title" maxlength="50" placeholder="例如：校园网月租" />
        </el-form-item>
        <el-form-item label="分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="选择支出分类" style="width: 100%">
            <el-option
              v-for="item in expenseCategories"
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
              :precision="2"
              :step="10"
              style="width: 160px"
            />
          </el-form-item>
          <el-form-item label="每月扣款日">
            <el-input-number v-model="form.billingDay" :min="1" :max="31" style="width: 160px" />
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

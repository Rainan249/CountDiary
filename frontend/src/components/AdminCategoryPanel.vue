<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { Category, CategoryPayload, RecordType } from '@/types'
import { adminApi } from '@/api'
import { CATEGORY_COLOR_PRESETS, CATEGORY_ICON_OPTIONS } from '@/constants/categoryOptions'
import CategorySticker from './CategorySticker.vue'

const filterType = ref<'ALL' | '1' | '2'>('ALL')
const categories = ref<Category[]>([])
const loading = ref(false)
const submitting = ref(false)
const dialogOpen = ref(false)
const editing = ref<Category | null>(null)
const formRef = ref<FormInstance>()

const form = reactive<CategoryPayload>({
  name: '',
  type: 1,
  icon: 'ShoppingBag',
  color: '#356891',
  sortOrder: 10,
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) callback(new Error('分类名称不能为空白字符'))
        else if (trimmed.length > 20) callback(new Error('分类名称最多 20 个字符'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
  icon: [{ required: true, message: '请选择图标', trigger: 'change' }],
  color: [
    { required: true, message: '请选择色值', trigger: 'change' },
    { pattern: /^#[0-9A-Fa-f]{6}$/, message: '颜色需为 #RRGGBB 格式', trigger: 'change' },
  ],
}

const isEditingBuiltIn = computed(() => editing.value?.isSystem === 1)

async function load(): Promise<void> {
  loading.value = true
  try {
    const typeParam = filterType.value === 'ALL' ? undefined : (Number(filterType.value) as RecordType)
    categories.value = await adminApi.listCategories(typeParam ? { type: typeParam } : {})
  } catch {
    categories.value = []
  } finally {
    loading.value = false
  }
}

function setFilter(next: 'ALL' | '1' | '2'): void {
  if (filterType.value === next) return
  filterType.value = next
  void load()
}

function openCreate(): void {
  editing.value = null
  form.name = ''
  form.type = filterType.value === '2' ? 2 : 1
  form.icon = form.type === 1 ? 'ShoppingBag' : 'Wallet'
  form.color = '#356891'
  form.sortOrder = categories.value.length + 1
  dialogOpen.value = true
}

function openEdit(row: Category): void {
  editing.value = row
  form.name = row.name
  form.type = row.type
  form.icon = row.icon
  form.color = row.color
  form.sortOrder = row.sortOrder
  dialogOpen.value = true
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  const payload: CategoryPayload = {
    name: form.name.trim(),
    type: form.type,
    icon: form.icon,
    color: form.color.trim().toUpperCase(),
    sortOrder: form.sortOrder,
  }

  submitting.value = true
  try {
    if (editing.value) {
      await adminApi.updateCategory(editing.value.id, payload)
      ElMessage.success('系统分类已更新')
    } else {
      await adminApi.createCategory(payload)
      ElMessage.success('系统分类已新增')
    }
    dialogOpen.value = false
    await load()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

async function removeCategory(row: Category): Promise<void> {
  if (row.isSystem === 1) {
    ElMessage.warning('核心内置分类不可删除')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除系统分类「${row.name}」？若已被全站任意账单（含回收站）或固定模板引用则无法删除。`,
      '删除系统分类',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  try {
    await adminApi.deleteCategory(row.id)
    ElMessage.success('系统分类已删除')
    await load()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

function rowCategory(row: unknown): Category {
  return row as Category
}

onMounted(() => {
  void load()
})

defineExpose({ reload: load })
</script>

<template>
  <section class="card admin-categories">
    <header class="ac-head">
      <div class="ac-title-group">
        <h2>系统分类管理</h2>
        <span class="ac-count-pill">共 {{ categories.length }} 项全站分类</span>
      </div>
      <button type="button" class="ac-primary-btn" @click="openCreate">
        <span aria-hidden="true">+</span>
        新增系统分类
      </button>
    </header>

    <div class="ac-toolbar">
      <div class="ac-pill-group" role="group" aria-label="收支类型筛选">
        <button
          type="button"
          class="ac-pill"
          :class="{ 'is-active': filterType === 'ALL' }"
          @click="setFilter('ALL')"
        >
          全部
        </button>
        <button
          type="button"
          class="ac-pill"
          :class="{ 'is-active': filterType === '1' }"
          @click="setFilter('1')"
        >
          支出分类
        </button>
        <button
          type="button"
          class="ac-pill"
          :class="{ 'is-active': filterType === '2' }"
          @click="setFilter('2')"
        >
          收入分类
        </button>
      </div>
      <span class="ac-hint">前 13 项为核心内置分类，支持编辑展示信息与排序，禁止删除以保障统计兼容</span>
    </div>

    <div class="ac-table-wrap">
      <el-table v-loading="loading" :data="categories" row-key="id" class="ac-table">
        <el-table-column label="ID" prop="id" width="66" align="center" />
        <el-table-column label="分类名称" min-width="200">
          <template #default="{ row }">
            <div class="ac-name-cell">
              <CategorySticker
                :category-id="row.id"
                :category-name="row.name"
                :icon="row.icon"
                :size="30"
              />
              <span class="ac-cat-name">{{ row.name }}</span>
              <span v-if="row.isSystem === 1" class="ac-tag is-core">核心内置</span>
              <span v-else class="ac-tag is-ext">系统扩展</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="96" align="center">
          <template #default="{ row }">
            <span class="ac-type-tag" :class="row.type === 1 ? 'is-expense' : 'is-income'">
              {{ row.type === 1 ? '支出' : '收入' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="图标标识" prop="icon" width="140" />
        <el-table-column label="色值" width="132">
          <template #default="{ row }">
            <span class="ac-color-cell">
              <i class="ac-swatch" :style="{ background: row.color }" />
              {{ row.color }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="排序权重" prop="sortOrder" width="96" align="center" />
        <el-table-column label="操作" width="136" align="right">
          <template #default="{ row }">
            <div class="ac-ops">
              <el-button link class="ac-link" @click="openEdit(rowCategory(row))">编辑</el-button>
              <span class="action-divider" aria-hidden="true" />
              <el-button
                link
                class="ac-link is-danger"
                :disabled="row.isSystem === 1"
                :title="row.isSystem === 1 ? '核心内置分类不可删除' : '删除系统分类'"
                @click="removeCategory(rowCategory(row))"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog
      v-model="dialogOpen"
      :title="editing ? '编辑系统分类' : '新增系统分类'"
      width="min(480px, 94vw)"
      append-to-body
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="ac-preview-box">
          <CategorySticker
            :category-id="editing?.id"
            :icon="form.icon"
            :category-name="form.name"
            :size="38"
          />
          <div>
            <strong>{{ form.name.trim() || '系统分类预览' }}</strong>
            <p>{{ form.type === 1 ? '支出分类' : '收入分类' }} · {{ form.icon }} · {{ form.color }}</p>
          </div>
        </div>

        <el-form-item label="分类名称" prop="name">
          <el-input v-model="form.name" maxlength="20" show-word-limit placeholder="请输入分类名称" />
        </el-form-item>

        <div class="ac-form-two">
          <el-form-item label="收支类型" prop="type">
            <el-radio-group v-model="form.type" :disabled="isEditingBuiltIn">
              <el-radio-button :value="1">支出</el-radio-button>
              <el-radio-button :value="2">收入</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="排序权重（升序）" prop="sortOrder">
            <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 130px" />
          </el-form-item>
        </div>

        <el-form-item label="选择图标" prop="icon">
          <div class="ac-icon-grid">
            <button
              v-for="opt in CATEGORY_ICON_OPTIONS"
              :key="opt.value"
              type="button"
              class="ac-icon-btn"
              :class="{ 'is-active': form.icon === opt.value }"
              @click="form.icon = opt.value"
            >
              <CategorySticker :icon="opt.value" :size="24" />
              <span>{{ opt.label }}</span>
            </button>
          </div>
        </el-form-item>

        <el-form-item label="分类色值" prop="color">
          <div class="ac-color-row">
            <button
              v-for="preset in CATEGORY_COLOR_PRESETS"
              :key="preset"
              type="button"
              class="ac-color-dot-btn"
              :class="{ 'is-active': form.color.toUpperCase() === preset.toUpperCase() }"
              :style="{ background: preset }"
              @click="form.color = preset"
            />
            <el-color-picker v-model="form.color" size="small" />
          </div>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.admin-categories {
  padding: 20px 22px 18px;
}

.ac-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
}

.ac-title-group {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ac-head h2 {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.ac-count-pill {
  padding: 3px 10px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface-soft);
  color: var(--muted);
  font-size: 11px;
  font-weight: 500;
}

.ac-primary-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  border: 1px solid var(--btn-primary-bg);
  border-radius: 8px;
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: transform 0.16s ease, background 0.16s ease;
}

.ac-primary-btn:hover {
  background: var(--btn-primary-hover);
  transform: translateY(-1px);
}

.ac-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin: 14px 0 12px;
  padding: 10px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
}

.ac-pill-group {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}

.ac-pill {
  padding: 5px 12px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--muted);
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
}

.ac-pill.is-active {
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.ac-hint {
  font-size: 11.5px;
  color: var(--muted-soft);
}

.ac-table-wrap {
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  overflow: hidden;
  background: var(--surface);
}

.ac-table {
  width: 100%;
  --el-table-header-bg-color: var(--surface-soft);
  --el-table-bg-color: var(--surface);
  --el-table-tr-bg-color: var(--surface);
  --el-table-border-color: var(--line-soft);
  --el-table-row-hover-bg-color: var(--surface-soft);
}

.ac-table :deep(.el-table__header th.el-table__cell) {
  padding: 10px 0;
  background: var(--surface-soft);
  border-bottom: 1px solid var(--line);
  color: var(--muted);
  font-size: 11.5px;
  font-weight: 600;
}

.ac-table :deep(.el-table__body td.el-table__cell) {
  padding: 11px 0;
  border-bottom: 1px solid var(--line-soft);
}

.ac-name-cell {
  display: inline-flex;
  align-items: center;
  gap: 9px;
}

.ac-cat-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.ac-tag {
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
}

.ac-tag.is-core {
  border: 1px solid var(--butter-line);
  background: var(--butter-soft);
  color: var(--butter-ink);
}

.ac-tag.is-ext {
  border: 1px solid var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.ac-type-tag {
  display: inline-flex;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 500;
}

.ac-type-tag.is-expense {
  background: var(--surface-soft);
  border: 1px solid var(--line);
  color: var(--ink-soft);
}

.ac-type-tag.is-income {
  background: var(--brand-soft);
  border: 1px solid var(--brand-line);
  color: var(--brand-dark);
}

.ac-color-cell {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 12px;
  color: var(--ink-soft);
  font-variant-numeric: tabular-nums;
}

.ac-swatch {
  width: 14px;
  height: 14px;
  border-radius: 4px;
  border: 1px solid rgba(34, 35, 34, 0.14);
  display: inline-block;
}

.ac-ops {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.ac-ops :deep(.el-button) {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
}

.ac-link {
  color: var(--brand-dark);
}

.ac-link.is-danger {
  color: var(--danger);
}

.ac-link.is-danger.is-disabled {
  color: var(--muted-soft);
  opacity: 0.55;
}

.ac-preview-box {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  margin-bottom: 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.ac-preview-box strong {
  font-size: 14px;
  color: var(--ink);
}

.ac-preview-box p {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--muted);
}

.ac-form-two {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
}

.ac-icon-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 7px;
}

.ac-icon-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 6px 4px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  background: var(--surface);
  color: var(--muted);
  font-family: inherit;
  font-size: 10.5px;
  cursor: pointer;
}

.ac-icon-btn.is-active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}

.ac-color-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.ac-color-dot-btn {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
}

.ac-color-dot-btn.is-active {
  border-color: var(--surface);
  box-shadow: 0 0 0 2px var(--ink);
}
</style>

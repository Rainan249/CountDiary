<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import type { Category, CategoryPayload, RecordType } from '@/types'
import { categoryApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { CATEGORY_COLOR_PRESETS, CATEGORY_ICON_OPTIONS } from '@/constants/categoryOptions'
import CategorySticker from './CategorySticker.vue'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()

const activeType = ref<RecordType>(1)
const list = ref<Category[]>([])
const loading = ref(false)
const saving = ref(false)
const busyId = ref<number | null>(null)
const formVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive<CategoryPayload>({
  name: '',
  type: 1,
  icon: 'ShoppingBag',
  color: '#356891',
  sortOrder: undefined,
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
    { required: true, message: '请选择颜色', trigger: 'change' },
    { pattern: /^#[0-9A-Fa-f]{6}$/, message: '颜色需为 #RRGGBB 格式', trigger: 'change' },
  ],
}

const customCategories = computed(() => list.value.filter((item) => Boolean(item.custom)))
const systemCategories = computed(() => list.value.filter((item) => !item.custom))

async function load(): Promise<void> {
  loading.value = true
  try {
    list.value = await categoryApi.list({ type: activeType.value })
  } catch {
    list.value = []
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editingId.value = null
  form.name = ''
  form.type = activeType.value
  form.icon = activeType.value === 1 ? 'ShoppingBag' : 'Wallet'
  form.color = '#356891'
  form.sortOrder = undefined
  formVisible.value = true
}

function openEdit(item: Category): void {
  editingId.value = item.id
  form.name = item.name
  form.type = item.type
  form.icon = item.icon
  form.color = item.color
  form.sortOrder = item.sortOrder
  formVisible.value = true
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

  saving.value = true
  try {
    if (editingId.value === null) {
      await categoryApi.create(payload)
      ElMessage.success('自定义分类已新增')
    } else {
      await categoryApi.update(editingId.value, payload)
      ElMessage.success('自定义分类已更新')
    }
    formVisible.value = false
    await Promise.all([load(), store.loadCategories(), store.refreshAll()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}

async function removeItem(item: Category): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除自定义分类「${item.name}」？若已被正常账单、回收站账单或固定模板引用则无法删除。`,
      '删除自定义分类',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  busyId.value = item.id
  try {
    await categoryApi.remove(item.id)
    ElMessage.success('分类已删除')
    await Promise.all([load(), store.loadCategories(), store.refreshAll()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    busyId.value = null
  }
}

watch(visible, (open) => {
  if (!open) return
  activeType.value = 1
  void load()
})

watch(activeType, () => {
  if (visible.value) void load()
})
</script>

<template>
  <el-dialog
    v-model="visible"
    title="自定义分类管理"
    width="min(620px, 95vw)"
    class="category-manager-dialog"
  >
    <div class="cm-toolbar">
      <div class="cm-type-pills" role="group" aria-label="分类类型">
        <button
          type="button"
          class="cm-pill"
          :class="{ 'is-active': activeType === 1 }"
          @click="activeType = 1"
        >
          支出分类
        </button>
        <button
          type="button"
          class="cm-pill"
          :class="{ 'is-active': activeType === 2 }"
          @click="activeType = 2"
        >
          收入分类
        </button>
      </div>
      <el-button type="primary" size="small" @click="openCreate">+ 新增自定义分类</el-button>
    </div>

    <div v-loading="loading" class="cm-content">
      <section class="cm-section">
        <div class="cm-section-head">
          <strong>我的自定义分类</strong>
          <span>{{ customCategories.length }} 项 · 仅自己可见，支持编辑与删除</span>
        </div>
        <div v-if="customCategories.length" class="cm-list">
          <div v-for="item in customCategories" :key="item.id" class="cm-row">
            <div class="cm-row-main">
              <CategorySticker :icon="item.icon" :category-name="item.name" :size="30" />
              <span class="cm-color-dot" :style="{ background: item.color }" />
              <span class="cm-row-name">{{ item.name }}</span>
              <span class="cm-badge is-custom">自定义</span>
            </div>
            <div class="cm-row-ops">
              <el-button link type="primary" @click="openEdit(item)">编辑</el-button>
              <span class="action-divider" aria-hidden="true" />
              <el-button
                link
                type="danger"
                :loading="busyId === item.id"
                @click="removeItem(item)"
              >
                删除
              </el-button>
            </div>
          </div>
        </div>
        <p v-else class="cm-empty">还没有自定义分类，点右上角「新增自定义分类」创建专属标签</p>
      </section>

      <section class="cm-section">
        <div class="cm-section-head">
          <strong>系统分类</strong>
          <span>{{ systemCategories.length }} 项 · 全站内置分类（只读）</span>
        </div>
        <div class="cm-system-grid">
          <span v-for="item in systemCategories" :key="item.id" class="cm-system-chip">
            <CategorySticker :category-id="item.id" :icon="item.icon" :category-name="item.name" :size="22" />
            <span>{{ item.name }}</span>
          </span>
        </div>
      </section>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="formVisible"
    :title="editingId === null ? '新增自定义分类' : '编辑自定义分类'"
    width="min(460px, 94vw)"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <div class="cm-preview-banner">
        <CategorySticker :icon="form.icon" :category-name="form.name" :size="38" />
        <div class="cm-preview-info">
          <strong>{{ form.name.trim() || '分类预览' }}</strong>
          <span>
            <i class="cm-color-dot" :style="{ background: form.color }" />
            {{ form.color }} · {{ form.type === 1 ? '支出分类' : '收入分类' }}
          </span>
        </div>
      </div>

      <el-form-item label="分类名称" prop="name">
        <el-input v-model="form.name" maxlength="20" show-word-limit placeholder="例如：宠物开销、社团活动" />
      </el-form-item>

      <el-form-item label="收支类型" prop="type">
        <el-radio-group v-model="form.type">
          <el-radio-button :value="1">支出</el-radio-button>
          <el-radio-button :value="2">收入</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="选择图标" prop="icon">
        <div class="cm-icon-grid">
          <button
            v-for="opt in CATEGORY_ICON_OPTIONS"
            :key="opt.value"
            type="button"
            class="cm-icon-item"
            :class="{ 'is-active': form.icon === opt.value }"
            @click="form.icon = opt.value"
          >
            <CategorySticker :icon="opt.value" :size="26" />
            <span>{{ opt.label }}</span>
          </button>
        </div>
      </el-form-item>

      <el-form-item label="选择颜色" prop="color">
        <div class="cm-color-row">
          <button
            v-for="preset in CATEGORY_COLOR_PRESETS"
            :key="preset"
            type="button"
            class="cm-color-swatch"
            :class="{ 'is-active': form.color.toUpperCase() === preset.toUpperCase() }"
            :style="{ background: preset }"
            :aria-label="preset"
            @click="form.color = preset"
          />
          <el-color-picker v-model="form.color" size="small" />
        </div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="formVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.cm-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.cm-type-pills {
  display: inline-flex;
  padding: 3px;
  gap: 3px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--surface-soft);
}

.cm-pill {
  padding: 5px 12px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--muted);
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.cm-pill.is-active {
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.cm-content {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 58vh;
  overflow-y: auto;
}

.cm-section {
  padding: 13px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
}

.cm-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.cm-section-head strong {
  font-size: 13px;
  color: var(--ink);
}

.cm-section-head span {
  font-size: 11px;
  color: var(--muted-soft);
}

.cm-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.cm-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface);
}

.cm-row-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.cm-row-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.cm-color-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  display: inline-block;
  flex-shrink: 0;
}

.cm-badge.is-custom {
  padding: 1px 7px;
  border-radius: 999px;
  border: 1px solid var(--butter-line);
  background: var(--butter-soft);
  color: var(--butter-ink);
  font-size: 10px;
  font-weight: 600;
}

.cm-row-ops {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.cm-row-ops .el-button {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
}

.cm-empty {
  padding: 14px 4px;
  text-align: center;
  font-size: 12px;
  color: var(--muted);
}

.cm-system-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.cm-system-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px 5px 6px;
  border: 1px solid var(--line-soft);
  border-radius: 9px;
  background: var(--surface);
  font-size: 12px;
  color: var(--ink-soft);
}

.cm-preview-banner {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  margin-bottom: 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.cm-preview-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.cm-preview-info strong {
  font-size: 14px;
  color: var(--ink);
}

.cm-preview-info span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.cm-icon-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 7px;
}

.cm-icon-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 7px 4px;
  border: 1px solid var(--line-soft);
  border-radius: 9px;
  background: var(--surface);
  color: var(--muted);
  font-family: inherit;
  font-size: 10.5px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease, color 0.15s ease;
}

.cm-icon-item:hover {
  border-color: var(--brand-line);
  color: var(--ink);
}

.cm-icon-item.is-active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}

.cm-color-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.cm-color-swatch {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.cm-color-swatch:hover {
  transform: scale(1.08);
}

.cm-color-swatch.is-active {
  border-color: var(--surface);
  box-shadow: 0 0 0 2px var(--ink);
}
</style>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type {
  VaultGoal,
  VaultGoalStatus,
  VaultRecordItem,
  VaultRecordType,
  VaultSourceTag,
} from '@/types'
import { vaultApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { todayStr } from '@/utils/date'
import MoneyText from './MoneyText.vue'

const props = defineProps<{
  initialGoalId?: number
  initialType?: VaultRecordType
}>()
const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const submitting = ref(false)
const goalSubmitting = ref(false)
const goalDialogVisible = ref(false)
const editingGoalId = ref<number | null>(null)
const recordSection = ref<HTMLElement>()

const form = reactive<{
  goalId?: number
  type: VaultRecordType
  sourceTag: VaultSourceTag
  amount?: number
  recordDate: string
  remark: string
}>({
  goalId: undefined,
  type: 1,
  sourceTag: '兼职奖学金',
  amount: undefined,
  recordDate: todayStr(),
  remark: '',
})

const goalForm = reactive<{
  name: string
  targetAmount?: number
  icon: string
  color: string | null
  status: VaultGoalStatus
}>({
  name: '',
  targetAmount: undefined,
  icon: '',
  color: '',
  status: 1,
})

const depositTags: VaultSourceTag[] = ['兼职奖学金', '红包回血', '其他存入']

const vault = computed(() => store.vault)
const goals = computed(() => vault.value?.goals ?? [])
const activeGoals = computed(() => goals.value.filter((goal) => goal.status === 1))
const recentRecords = computed(() => vault.value?.records ?? [])
const sourceOptions = computed<VaultSourceTag[]>(() =>
  form.type === 1 ? depositTags : ['心愿支取'],
)
const isTypeLocked = computed(() => props.initialType !== undefined)
const isGoalLocked = computed(() => props.initialGoalId !== undefined)
const dialogTitle = computed(() => {
  if (isTypeLocked.value) {
    return form.type === 1 ? '存入小金库' : '取出小金库'
  }
  return '我的小金库'
})
const selectedGoal = computed(() => goals.value.find((goal) => goal.id === form.goalId))
const selectedGoalProgress = computed(() =>
  selectedGoal.value ? Math.min(100, Math.max(0, selectedGoal.value.progressRate)) : 0,
)
const goalRecords = computed(() =>
  selectedGoal.value
    ? recentRecords.value.filter((r) => r.goalId === selectedGoal.value!.id)
    : recentRecords.value,
)
const editingGoal = computed(() =>
  editingGoalId.value === null
    ? null
    : goals.value.find((goal) => goal.id === editingGoalId.value) ?? null,
)

watch(visible, (open) => {
  if (!open) return
  form.recordDate = todayStr()
  form.amount = undefined
  form.remark = ''
  form.type = props.initialType ?? 1
  form.sourceTag = form.type === 1 ? '兼职奖学金' : '心愿支取'
  if (props.initialGoalId !== undefined) {
    form.goalId = props.initialGoalId
  }
  syncGoalSelection()
  void store
    .loadVaultSummary()
    .then(() => syncGoalSelection())
    .catch(() => undefined)
})

watch(
  () => form.type,
  (type) => {
    form.sourceTag = type === 1 ? '兼职奖学金' : '心愿支取'
    if (type === 1 && selectedGoal.value?.status === 2) {
      form.goalId = activeGoals.value[0]?.id
    }
  },
)

watch(goals, () => syncGoalSelection())

function syncGoalSelection(): void {
  const current = goals.value.find((goal) => goal.id === form.goalId)
  if (!current || (form.type === 1 && current.status === 2)) {
    form.goalId =
      form.type === 1
        ? activeGoals.value[0]?.id
        : (activeGoals.value[0]?.id ?? goals.value[0]?.id)
  }
}

function asRecord(row: unknown): VaultRecordItem {
  return row as VaultRecordItem
}

function openCreateGoal(): void {
  editingGoalId.value = null
  Object.assign(goalForm, {
    name: '',
    targetAmount: undefined,
    icon: '',
    color: '#2563eb',
    status: 1,
  })
  goalDialogVisible.value = true
}

function openEditGoal(target?: VaultGoal): void {
  const goal = target ?? selectedGoal.value
  if (!goal) return
  editingGoalId.value = goal.id
  Object.assign(goalForm, {
    name: goal.name,
    targetAmount: goal.targetAmount,
    icon: goal.icon ?? '',
    color: goal.color ?? '',
    status: goal.status,
  })
  goalDialogVisible.value = true
}

defineExpose({
  openCreateGoal,
  openEditGoal,
})

async function submitGoal(): Promise<void> {
  const name = goalForm.name.trim()
  if (!name) {
    ElMessage.warning('请输入目标名称')
    return
  }
  if (name.length > 32) {
    ElMessage.warning('目标名称最长 32 个字符')
    return
  }
  if (goalForm.targetAmount === undefined || goalForm.targetAmount <= 0) {
    ElMessage.warning('目标金额需大于 0')
    return
  }
  goalSubmitting.value = true
  try {
    if (editingGoalId.value !== null) {
      await vaultApi.updateGoal(editingGoalId.value, {
        name,
        targetAmount: goalForm.targetAmount,
        icon: goalForm.icon.trim(),
        color: goalForm.color?.trim() ?? '',
        status: goalForm.status,
      })
      ElMessage.success('目标已更新')
    } else {
      await vaultApi.createGoal({
        name,
        targetAmount: goalForm.targetAmount,
        icon: goalForm.icon.trim() || undefined,
        color: goalForm.color?.trim() || undefined,
      })
      ElMessage.success('目标已创建')
    }
    goalDialogVisible.value = false
    await store.refreshDashboard()
    syncGoalSelection()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    goalSubmitting.value = false
  }
}

async function submitRecord(): Promise<void> {
  if (!form.goalId || !selectedGoal.value) {
    ElMessage.warning('请选择存入/取出的目标')
    return
  }
  if (form.type === 1 && selectedGoal.value.status === 2) {
    ElMessage.warning('该目标已归档，不能继续存入')
    return
  }
  if (form.amount === undefined || form.amount <= 0) {
    ElMessage.warning('请输入大于 0 的金额')
    return
  }
  if (!form.recordDate) {
    ElMessage.warning('请选择日期')
    return
  }
  if (form.type === 2 && form.amount > selectedGoal.value.balance) {
    ElMessage.warning(`「${selectedGoal.value.name}」最多可取出 ${formatMoney(selectedGoal.value.balance)} 元`)
    return
  }
  submitting.value = true
  try {
    await vaultApi.create({
      goalId: form.goalId,
      type: form.type,
      sourceTag: form.sourceTag,
      amount: form.amount,
      recordDate: form.recordDate,
      remark: form.remark.trim(),
    })
    ElMessage.success(form.type === 1 ? '已存入目标' : '已从目标取出')
    form.amount = undefined
    form.remark = ''
    await store.refreshDashboard()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

async function removeRecord(record: VaultRecordItem): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除「${record.goalName}」的这笔${record.type === 1 ? '存入' : '取出'}记录？`,
      '删除小金库记录',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await vaultApi.remove(record.id)
    ElMessage.success('已删除')
    await store.refreshDashboard()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

function sourceType(record: VaultRecordItem): 'success' | 'warning' {
  return record.type === 1 ? 'success' : 'warning'
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    :width="isGoalLocked ? 'min(740px, 96vw)' : 'min(860px, 96vw)'"
    class="vault-dialog"
  >
    <div class="vault-body">
      <section class="vault-hero">
        <div v-if="selectedGoal" class="vault-hero-main">
          <p class="vault-label">
            当前目标 · {{ selectedGoal.name }}
            <span v-if="selectedGoal.status === 2" class="goal-archived">已归档</span>
            <span v-else>· {{ selectedGoal.recordCount }} 笔流水</span>
          </p>
          <p class="vault-balance"><MoneyText :value="selectedGoal.balance" /></p>
          <p class="vault-goal-text">
            目标金额 <MoneyText :value="selectedGoal.targetAmount" /> · 还差
            <MoneyText :value="selectedGoal.remaining" /> · 进度
            {{ selectedGoal.progressRate.toFixed(2) }}%
          </p>
          <el-progress
            :percentage="selectedGoalProgress"
            :stroke-width="7"
            :show-text="false"
            :color="selectedGoal.color || '#2563eb'"
            class="vault-progress"
          />
        </div>
        <div v-else class="vault-hero-main">
          <p class="vault-label">心愿目标</p>
          <p class="vault-goal-text">还没有心愿目标，点击右侧新建一个吧</p>
        </div>
        <div v-if="!isGoalLocked" class="vault-hero-actions">
          <el-button v-if="selectedGoal" plain @click="openEditGoal()">编辑目标</el-button>
          <el-button type="primary" plain @click="openCreateGoal">+ 新建目标</el-button>
        </div>
      </section>

      <section ref="recordSection" class="vault-form">
        <div class="vault-form-head">
          <el-radio-group v-if="!isTypeLocked" v-model="form.type" size="small">
            <el-radio-button :value="1">存入</el-radio-button>
            <el-radio-button :value="2">取出</el-radio-button>
          </el-radio-group>
          <span class="muted small">
            {{
              form.type === 1
                ? '奖学金、兼职、红包、闲鱼回血都可以按目标存起来'
                : '仅扣减当前目标余额，不影响其他心愿目标'
            }}
          </span>
        </div>
        <div class="vault-form-grid">
          <el-select
            v-if="!isGoalLocked"
            v-model="form.goalId"
            size="small"
            placeholder="选择目标"
            style="width: 140px"
          >
            <el-option
              v-for="goal in goals"
              :key="goal.id"
              :label="goal.status === 2 ? `${goal.name}（已归档）` : goal.name"
              :value="goal.id"
              :disabled="form.type === 1 && goal.status === 2"
            />
          </el-select>
          <el-date-picker
            v-model="form.recordDate"
            type="date"
            value-format="YYYY-MM-DD"
            :clearable="false"
            size="small"
            style="width: 132px"
          />
          <el-select
            v-model="form.sourceTag"
            size="small"
            filterable
            allow-create
            default-first-option
            placeholder="选择或输入来源"
            style="width: 136px"
          >
            <el-option v-for="tag in sourceOptions" :key="tag" :label="tag" :value="tag" />
          </el-select>
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :max="99999999.99"
            :precision="2"
            :controls="false"
            size="small"
            placeholder="金额"
            style="width: 108px"
          />
          <el-input
            v-model="form.remark"
            size="small"
            maxlength="200"
            placeholder="备注（可选）"
            class="vault-remark-input"
          />
          <el-button
            type="primary"
            size="small"
            class="vault-submit-btn"
            :loading="submitting"
            @click="submitRecord"
          >
            {{ form.type === 1 ? '存入' : '取出' }}
          </el-button>
        </div>
        <p v-if="selectedGoal" class="vault-form-hint">
          <template v-if="form.type === 2">
            当前目标可取出 <MoneyText :value="selectedGoal.balance" />，不超过该目标余额
          </template>
          <template v-else>
            存入「{{ selectedGoal.name }}」后，该目标已攒
            <MoneyText :value="Number((selectedGoal.balance + Number(form.amount || 0)).toFixed(2))" />
          </template>
        </p>
      </section>

      <section v-if="!isGoalLocked" class="vault-history">
        <header class="vault-section-head">
          <h4>{{ selectedGoal ? `${selectedGoal.name} · 最近明细` : '最近明细' }}</h4>
          <span class="muted small">共 {{ goalRecords.length }} 笔</span>
        </header>
        <el-table :data="goalRecords" size="small" max-height="240" empty-text="还没有小金库记录">
          <el-table-column prop="recordDate" label="日期" width="105" />
          <el-table-column label="目标" min-width="110">
            <template #default="{ row }">
              <span class="vault-record-goal">{{ row.goalName || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="125">
            <template #default="{ row }">
              <el-tag size="small" :type="sourceType(asRecord(row))" effect="plain">{{ row.sourceTag }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '—' }}</template>
          </el-table-column>
          <el-table-column label="金额" width="120" align="right">
            <template #default="{ row }">
              <MoneyText
                :value="row.amount"
                :sign="row.type === 1 ? '+' : '-'"
                :class="['vault-row-amount', { 'is-out': row.type === 2 }]"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ row }">
              <el-button link type="danger" size="small" @click="removeRecord(asRecord(row))">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>

    <el-dialog
      v-model="goalDialogVisible"
      :title="editingGoalId === null ? '新建心愿目标' : `编辑「${editingGoal?.name ?? ''}」`"
      width="min(440px, 92vw)"
      append-to-body
    >
      <el-form label-width="84px" class="goal-form">
        <el-form-item label="目标名称" required>
          <el-input v-model="goalForm.name" maxlength="32" show-word-limit placeholder="如：买 iPad" />
        </el-form-item>
        <el-form-item label="目标金额" required>
          <el-input-number
            v-model="goalForm.targetAmount"
            :min="0.01"
            :max="99999999.99"
            :precision="2"
            :step="100"
            controls-position="right"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="图标">
          <el-input v-model="goalForm.icon" maxlength="10" placeholder="可选，如 📱 ✈️ 🛟" />
        </el-form-item>
        <el-form-item label="颜色">
          <el-color-picker v-model="goalForm.color" />
          <span class="muted small goal-color-hint">用于总览表进度条与图标底色</span>
        </el-form-item>
        <el-form-item v-if="editingGoalId !== null" label="状态">
          <el-radio-group v-model="goalForm.status">
            <el-radio-button :value="1">进行中</el-radio-button>
            <el-radio-button :value="2">已归档</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="goalDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="goalSubmitting" @click="submitGoal">保存</el-button>
      </template>
    </el-dialog>
  </el-dialog>
</template>

<style scoped>
.vault-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.vault-hero {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 20px;
  border-radius: 12px;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--line);
  border-left: 3px solid var(--brand);
  box-shadow: var(--shadow-card);
}

.vault-hero-main {
  flex: 1;
  min-width: 0;
}

.vault-hero-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.vault-label {
  font-size: 12px;
  color: var(--muted);
}

.vault-balance {
  margin-top: 6px;
  font-family: var(--font-display);
  font-size: 32px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.vault-balance :deep(.money-symbol) {
  font-size: 0.48em;
  opacity: 0.48;
}

.vault-goal-text {
  margin-top: 5px;
  font-size: 12px;
  color: var(--muted);
}

.vault-goal-text :deep(.money-symbol) {
  opacity: 0.6;
}

.vault-progress {
  margin-top: 12px;
  max-width: 340px;
}

.vault-progress :deep(.el-progress-bar__outer) {
  background: var(--line);
}

.vault-progress :deep(.el-progress-bar__inner) {
  background: var(--brand) !important;
}

.vault-hero :deep(.el-button.is-plain) {
  color: var(--ink);
  border-color: var(--line);
  background: var(--surface-soft);
}

.vault-surplus {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 10px;
  background: var(--brand-soft);
  border: 1px solid var(--brand-line);
  font-size: 12px;
  color: var(--brand-dark);
}

.vault-surplus strong {
  font-size: 14px;
  color: var(--brand-dark);
}

.vault-surplus-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.vault-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 8px;
}

.vault-section-head h4 {
  font-size: 13px;
  font-weight: 600;
}

.goal-table :deep(.el-table__footer-wrapper td) {
  font-weight: 600;
  background: var(--gold-soft);
}

.goal-name {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.goal-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex-shrink: 0;
  border-radius: 8px;
  font-size: 15px;
  background: var(--brand-soft);
}

.goal-name-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.goal-name-text {
  font-size: 13px;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.goal-archived {
  align-self: flex-start;
  padding: 0 5px;
  border-radius: 4px;
  font-size: 10px;
  color: var(--muted);
  background: var(--surface-soft, rgba(0, 0, 0, 0.04));
}

.goal-progress {
  display: flex;
  align-items: center;
  gap: 8px;
}

.goal-progress :deep(.el-progress) {
  flex: 1;
  min-width: 60px;
}

.goal-progress-text {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.vault-form {
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
}

.vault-form-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.vault-form-grid {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.vault-remark-input {
  flex: 1;
  min-width: 110px;
}

.vault-submit-btn {
  margin-left: auto;
  flex-shrink: 0;
}

.vault-form-hint {
  margin-top: 8px;
  font-size: 11px;
  color: var(--muted);
}

.vault-record-goal {
  font-size: 12px;
  color: var(--brand-dark);
}

.vault-row-amount {
  font-size: 13px;
  font-weight: 600;
  color: var(--brand);
  font-variant-numeric: tabular-nums;
}

.vault-row-amount :deep(.money-symbol) {
  opacity: 0.5;
}

.vault-row-amount.is-out {
  color: var(--warning);
}

.goal-form {
  padding-top: 4px;
}

.goal-color-hint {
  margin-left: 10px;
}

@media (max-width: 640px) {
  .vault-hero {
    flex-direction: column;
    align-items: stretch;
  }

  .vault-surplus {
    flex-direction: column;
    align-items: stretch;
  }

  .vault-surplus-actions {
    justify-content: flex-end;
  }
}
</style>

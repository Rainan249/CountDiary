<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { TableColumnCtx } from 'element-plus'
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
import { monthLabel, todayStr } from '@/utils/date'
import MoneyText from './MoneyText.vue'

const props = defineProps<{
  initialGoalId?: number
  initialType?: VaultRecordType
}>()
const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const submitting = ref(false)
const transferring = ref(false)
const goalSubmitting = ref(false)
const goalDialogVisible = ref(false)
const editingGoalId = ref<number | null>(null)
const transferGoalId = ref<number>()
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
const totalBalance = computed(() => vault.value?.totalBalance ?? 0)
const goalAmount = computed(() => vault.value?.goalAmount ?? 0)
const overallProgress = computed(() => vault.value?.progressRate ?? 0)
const progressPct = computed(() => Math.min(100, Math.max(0, overallProgress.value)))
const lastMonthSurplus = computed(() => vault.value?.lastMonthSurplus ?? 0)
const recentRecords = computed(() => vault.value?.records ?? [])
const sourceOptions = computed<VaultSourceTag[]>(() =>
  form.type === 1 ? depositTags : ['心愿支取'],
)
const selectedGoal = computed(() => goals.value.find((goal) => goal.id === form.goalId))
const remainingTotal = computed(() => Math.max(0, goalAmount.value - totalBalance.value))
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
  if (!transferGoalId.value || !activeGoals.value.some((goal) => goal.id === transferGoalId.value)) {
    transferGoalId.value = activeGoals.value[0]?.id
  }
}

function asGoal(row: unknown): VaultGoal {
  return row as VaultGoal
}

function asRecord(row: unknown): VaultRecordItem {
  return row as VaultRecordItem
}

function summaryMethod({ columns }: { columns: TableColumnCtx<VaultGoal>[] }): string[] {
  return columns.map((_, index) => {
    switch (index) {
      case 0:
        return '合计'
      case 1:
        return `¥${formatMoney(goalAmount.value)}`
      case 2:
        return `¥${formatMoney(totalBalance.value)}`
      case 3:
        return `${overallProgress.value.toFixed(2)}%`
      case 4:
        return `¥${formatMoney(remainingTotal.value)}`
      default:
        return ''
    }
  })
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

function openEditGoal(goal: VaultGoal): void {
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

async function removeGoal(goal: VaultGoal): Promise<void> {
  if (goal.recordCount > 0) {
    ElMessage.warning(
      `「${goal.name}」下已有 ${goal.recordCount} 笔流水，请先清空流水或改为归档`,
    )
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除目标「${goal.name}」？该操作不可恢复。`,
      '删除心愿目标',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await vaultApi.deleteGoal(goal.id)
    ElMessage.success('目标已删除')
    await store.refreshDashboard()
    syncGoalSelection()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

function quickRecord(goal: VaultGoal, type: VaultRecordType): void {
  if (type === 1 && goal.status === 2) {
    ElMessage.warning('该目标已归档，不能继续存入')
    return
  }
  form.goalId = goal.id
  form.type = type
  recordSection.value?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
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

async function transferLastMonth(): Promise<void> {
  const month = vault.value?.lastMonth
  if (!month) return
  if (!transferGoalId.value) {
    ElMessage.warning('请选择要转入的目标')
    return
  }
  const target = goals.value.find((goal) => goal.id === transferGoalId.value)
  transferring.value = true
  try {
    const result = await vaultApi.transferSurplus({ month, goalId: transferGoalId.value })
    ElMessage.success(
      `已将 ${formatMoney(result.amount)} 元结余转入「${target?.name ?? '心愿目标'}」`,
    )
    await store.refreshDashboard()
    syncGoalSelection()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    transferring.value = false
  }
}

function sourceType(record: VaultRecordItem): 'success' | 'warning' {
  return record.type === 1 ? 'success' : 'warning'
}
</script>

<template>
  <el-dialog
    v-model="visible"
    title="我的小金库"
    width="min(940px, 96vw)"
    class="vault-dialog"
  >
    <div class="vault-body">
      <section class="vault-hero">
        <div class="vault-hero-main">
          <p class="vault-label">小金库总余额 · 共 {{ goals.length }} 个目标</p>
          <p class="vault-balance"><MoneyText :value="totalBalance" /></p>
          <p class="vault-goal-text">
            合计目标 <MoneyText :value="goalAmount" /> · 合计进度
            {{ overallProgress.toFixed(2) }}%
          </p>
          <el-progress
            :percentage="progressPct"
            :stroke-width="7"
            :show-text="false"
            color="#2563eb"
            class="vault-progress"
          />
        </div>
        <el-button type="primary" plain @click="openCreateGoal">+ 新建目标</el-button>
      </section>

      <div v-if="lastMonthSurplus > 0 && activeGoals.length > 0" class="vault-surplus">
        <span>
          {{ monthLabel(vault?.lastMonth ?? '') }}还有
          <strong><MoneyText :value="lastMonthSurplus" /></strong>
          生活费结余未转入
        </span>
        <div class="vault-surplus-actions">
          <el-select v-model="transferGoalId" size="small" style="width: 150px">
            <el-option
              v-for="goal in activeGoals"
              :key="goal.id"
              :label="goal.name"
              :value="goal.id"
            />
          </el-select>
          <el-button size="small" type="primary" plain :loading="transferring" @click="transferLastMonth">
            一键转入
          </el-button>
        </div>
      </div>

      <section class="vault-goals">
        <header class="vault-section-head">
          <h4>目标总览</h4>
          <span class="muted small">每个目标独立记账，取出仅扣减对应目标余额</span>
        </header>
        <el-table
          :data="goals"
          size="small"
          class="goal-table"
          show-summary
          :summary-method="summaryMethod"
          empty-text="还没有心愿目标，先新建一个吧"
        >
          <el-table-column label="目标名称" min-width="160">
            <template #default="{ row }">
              <div class="goal-name">
                <span
                  class="goal-icon"
                  :style="{ color: row.color || undefined, background: row.color ? `${row.color}1f` : undefined }"
                >
                  <template v-if="row.icon">{{ row.icon }}</template>
                  <svg
                    v-else
                    viewBox="0 0 24 24"
                    width="15"
                    height="15"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.9"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 3l2.2 5.4L20 10.6l-4.2 3.8 1.2 5.6L12 17l-5 3 1.2-5.6L4 10.6l5.8-2.2L12 3z" />
                  </svg>
                </span>
                <div class="goal-name-main">
                  <span class="goal-name-text">{{ row.name }}</span>
                  <span v-if="row.status === 2" class="goal-archived">已归档</span>
                  <span v-else class="muted small">{{ row.recordCount }} 笔流水</span>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="目标金额" width="115" align="right">
            <template #default="{ row }"><MoneyText :value="row.targetAmount" /></template>
          </el-table-column>
          <el-table-column label="已攒" width="115" align="right">
            <template #default="{ row }"><MoneyText :value="row.balance" /></template>
          </el-table-column>
          <el-table-column label="进度" min-width="170">
            <template #default="{ row }">
              <div class="goal-progress">
                <el-progress
                  :percentage="Math.min(100, Math.max(0, row.progressRate))"
                  :stroke-width="6"
                  :show-text="false"
                  :color="row.color || 'var(--vault)'"
                />
                <span class="goal-progress-text">{{ row.progressRate.toFixed(2) }}%</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="剩余" width="115" align="right">
            <template #default="{ row }"><MoneyText :value="row.remaining" /></template>
          </el-table-column>
          <el-table-column label="操作" width="220" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="quickRecord(asGoal(row), 1)">存入</el-button>
              <el-button link type="warning" size="small" @click="quickRecord(asGoal(row), 2)">取出</el-button>
              <el-button link size="small" @click="openEditGoal(asGoal(row))">编辑</el-button>
              <el-button link type="danger" size="small" @click="removeGoal(asGoal(row))">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section ref="recordSection" class="vault-form">
        <div class="vault-form-head">
          <el-radio-group v-model="form.type" size="small">
            <el-radio-button :value="1">存入</el-radio-button>
            <el-radio-button :value="2">取出</el-radio-button>
          </el-radio-group>
          <span class="muted small">奖学金、兼职、红包、闲鱼回血都可以按目标存起来</span>
        </div>
        <div class="vault-form-grid">
          <el-select v-model="form.goalId" size="small" placeholder="选择目标" style="width: 150px">
            <el-option
              v-for="goal in goals"
              :key="goal.id"
              :label="goal.status === 2 ? `${goal.name}（已归档）` : goal.name"
              :value="goal.id"
              :disabled="form.type === 1 && goal.status === 2"
            />
          </el-select>
          <el-select v-model="form.sourceTag" size="small" style="width: 130px">
            <el-option v-for="tag in sourceOptions" :key="tag" :label="tag" :value="tag" />
          </el-select>
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :max="99999999.99"
            :precision="2"
            :step="50"
            size="small"
            controls-position="right"
            placeholder="金额"
            style="width: 140px"
          />
          <el-date-picker
            v-model="form.recordDate"
            type="date"
            value-format="YYYY-MM-DD"
            :clearable="false"
            size="small"
            style="width: 140px"
          />
          <el-input
            v-model="form.remark"
            size="small"
            maxlength="200"
            placeholder="备注（可选）"
            class="vault-remark-input"
          />
          <el-button type="primary" size="small" :loading="submitting" @click="submitRecord">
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

      <section class="vault-history">
        <header class="vault-section-head">
          <h4>最近明细</h4>
          <span class="muted small">跨目标共 {{ recentRecords.length }} 笔</span>
        </header>
        <el-table :data="recentRecords" size="small" max-height="240" empty-text="还没有小金库记录">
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
  min-width: 120px;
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

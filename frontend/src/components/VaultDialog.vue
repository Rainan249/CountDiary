<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { VaultRecordItem, VaultRecordType, VaultSourceTag } from '@/types'
import { vaultApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { monthLabel, todayStr } from '@/utils/date'
import MoneyText from './MoneyText.vue'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const submitting = ref(false)
const transferring = ref(false)
const savingGoal = ref(false)
const goalInput = ref(1000)
const form = reactive<{
  type: VaultRecordType
  sourceTag: VaultSourceTag
  amount?: number
  recordDate: string
  remark: string
}>({
  type: 1,
  sourceTag: '兼职奖学金',
  amount: undefined,
  recordDate: todayStr(),
  remark: '',
})

const depositTags: VaultSourceTag[] = ['兼职奖学金', '红包回血', '其他存入']

const vault = computed(() => store.vault)
const balance = computed(() => vault.value?.totalBalance ?? 0)
const goal = computed(() => vault.value?.goalAmount ?? 0)
const progressPct = computed(() => Math.min(100, Math.max(0, vault.value?.progressRate ?? 0)))
const lastMonthSurplus = computed(() => vault.value?.lastMonthSurplus ?? 0)
const recentRecords = computed(() => vault.value?.records ?? [])
const sourceOptions = computed<VaultSourceTag[]>(() =>
  form.type === 1 ? depositTags : ['心愿支取'],
)

watch(visible, (open) => {
  if (!open) return
  goalInput.value = goal.value
  if (form.type === 1) form.sourceTag = '兼职奖学金'
  form.recordDate = todayStr()
  void store.loadVaultSummary().then(() => {
    goalInput.value = store.vault?.goalAmount ?? 1000
  }).catch(() => undefined)
})

watch(
  () => form.type,
  (type) => {
    form.sourceTag = type === 1 ? '兼职奖学金' : '心愿支取'
  },
)

async function submitRecord(): Promise<void> {
  if (form.amount === undefined || form.amount <= 0) {
    ElMessage.warning('请输入大于 0 的金额')
    return
  }
  submitting.value = true
  try {
    await vaultApi.create({
      type: form.type,
      sourceTag: form.sourceTag,
      amount: form.amount,
      recordDate: form.recordDate,
      remark: form.remark.trim(),
    })
    ElMessage.success(form.type === 1 ? '已存入小金库' : '已从小金库取出')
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
      `确认删除「${record.remark || record.sourceTag}」这笔小金库记录？`,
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

async function saveGoal(): Promise<void> {
  if (!goalInput.value || goalInput.value <= 0) {
    ElMessage.warning('心愿目标需大于 0')
    return
  }
  savingGoal.value = true
  try {
    await vaultApi.saveGoal({ goalAmount: goalInput.value })
    ElMessage.success('心愿目标已更新')
    await store.refreshDashboard()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    savingGoal.value = false
  }
}

async function transferLastMonth(): Promise<void> {
  const month = vault.value?.lastMonth
  if (!month) return
  transferring.value = true
  try {
    const result = await vaultApi.transferSurplus({ month })
    ElMessage.success(`已将 ${formatMoney(result.amount)} 元结余转入小金库`)
    await store.refreshDashboard()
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
  <el-dialog v-model="visible" title="我的小金库" width="min(560px, 94vw)" top="8vh" class="vault-dialog">
    <div class="vault-body">
      <section class="vault-hero">
        <div class="vault-hero-main">
          <p class="vault-label">小金库余额</p>
          <p class="vault-balance"><MoneyText :value="balance" /></p>
          <p class="vault-goal-text">
            心愿目标 <MoneyText :value="goal" /> · 已攒 {{ progressPct.toFixed(2) }}%
          </p>
          <el-progress
            :percentage="progressPct"
            :stroke-width="7"
            :show-text="false"
            color="#d4af37"
            class="vault-progress"
          />
        </div>
        <div class="vault-goal-edit">
          <el-input-number
            v-model="goalInput"
            :min="0.01"
            :max="99999999.99"
            :precision="2"
            :step="100"
            size="small"
            controls-position="right"
          />
          <el-button size="small" :loading="savingGoal" @click="saveGoal">保存目标</el-button>
        </div>
      </section>

      <div v-if="lastMonthSurplus > 0" class="vault-surplus">
        <span>
          {{ monthLabel(vault?.lastMonth ?? '') }}还有
          <strong><MoneyText :value="lastMonthSurplus" /></strong>
          生活费结余未转入
        </span>
        <el-button size="small" type="primary" plain :loading="transferring" @click="transferLastMonth">
          一键转入
        </el-button>
      </div>

      <section class="vault-form">
        <div class="vault-form-head">
          <el-radio-group v-model="form.type" size="small">
            <el-radio-button :value="1">存入</el-radio-button>
            <el-radio-button :value="2">支取</el-radio-button>
          </el-radio-group>
          <span class="muted small">奖学金、兼职、红包、闲鱼回血都存这里</span>
        </div>
        <div class="vault-form-grid">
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
      </section>

      <section class="vault-history">
        <header class="vault-history-head">
          <h4>最近明细</h4>
          <span class="muted small">共 {{ recentRecords.length }} 笔</span>
        </header>
        <div v-if="recentRecords.length === 0" class="vault-empty">
          还没有小金库记录。奖学金、兼职或红包到账后，来这里存第一笔。
        </div>
        <ul v-else class="vault-list">
          <li v-for="record in recentRecords" :key="record.id" class="vault-row">
            <div class="vault-row-main">
              <el-tag size="small" :type="sourceType(record)" effect="plain">{{ record.sourceTag }}</el-tag>
              <span class="vault-row-remark">{{ record.remark || '—' }}</span>
            </div>
            <div class="vault-row-side">
              <MoneyText
                :value="record.amount"
                :sign="record.type === 1 ? '+' : '-'"
                :class="['vault-row-amount', { 'is-out': record.type === 2 }]"
              />
              <span class="vault-row-date">{{ record.recordDate }}</span>
              <el-button link type="danger" size="small" @click="removeRecord(record)">删除</el-button>
            </div>
          </li>
        </ul>
      </section>
    </div>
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
  border-radius: 16px;
  color: #f7f2e6;
  background:
    radial-gradient(110% 130% at 100% 0%, rgba(212, 175, 55, 0.22) 0%, rgba(212, 175, 55, 0) 58%),
    linear-gradient(150deg, #26211a 0%, #1b1712 48%, #161412 100%);
  border: 1px solid rgba(212, 175, 55, 0.28);
  box-shadow:
    inset 0 1px 0 rgba(212, 175, 55, 0.18),
    0 22px 44px -34px rgba(10, 8, 5, 0.65);
}

.vault-hero-main {
  flex: 1;
  min-width: 0;
}

.vault-label {
  font-size: 12px;
  color: rgba(244, 242, 234, 0.55);
}

.vault-balance {
  margin-top: 6px;
  font-family: var(--font-display);
  font-size: 32px;
  font-weight: 600;
  letter-spacing: -0.03em;
  color: #f7f5ee;
  font-variant-numeric: tabular-nums;
}

.vault-balance :deep(.money-symbol) {
  font-size: 0.48em;
  opacity: 0.4;
}

.vault-goal-text {
  margin-top: 5px;
  font-size: 12px;
  color: rgba(244, 242, 234, 0.52);
}

.vault-goal-text :deep(.money-symbol) {
  opacity: 0.5;
}

.vault-progress {
  margin-top: 12px;
  max-width: 320px;
}

.vault-progress :deep(.el-progress-bar__outer) {
  background: rgba(212, 175, 55, 0.16);
}

.vault-progress :deep(.el-progress-bar__inner) {
  background: linear-gradient(90deg, #c8a96b 0%, #e5c158 100%) !important;
}

.vault-hero :deep(.el-input__wrapper) {
  background: rgba(255, 255, 255, 0.08);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.14) inset;
}

.vault-hero :deep(.el-input__inner) {
  color: #f4f2ea;
}

.vault-hero :deep(.el-input__wrapper.is-focus) {
  background: rgba(255, 255, 255, 0.12);
  box-shadow:
    0 0 0 1px rgba(255, 255, 255, 0.4) inset,
    0 0 0 4px rgba(255, 255, 255, 0.08);
}

.vault-goal-edit {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-end;
}

.vault-surplus {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 10px;
  background: var(--gold-soft);
  border: 1px solid var(--brand-line);
  font-size: 12px;
  color: #7a5b22;
}

.vault-surplus strong {
  font-size: 14px;
  color: var(--brand-dark);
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

.vault-history-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 6px;
}

.vault-history-head h4 {
  font-size: 13px;
  font-weight: 600;
}

.vault-empty {
  padding: 18px 12px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  text-align: center;
  font-size: 12px;
  color: var(--muted);
}

.vault-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.vault-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 2px;
  border-bottom: 1px solid var(--line-soft);
}

.vault-row:last-child {
  border-bottom: none;
}

.vault-row-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.vault-row-remark {
  font-size: 12px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vault-row-side {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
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

.vault-row-date {
  font-size: 11px;
  color: var(--muted-soft);
}

@media (max-width: 560px) {
  .vault-hero {
    flex-direction: column;
    align-items: stretch;
  }

  .vault-goal-edit {
    flex-direction: row;
    align-items: center;
  }

  .vault-row-remark {
    max-width: 90px;
  }
}
</style>

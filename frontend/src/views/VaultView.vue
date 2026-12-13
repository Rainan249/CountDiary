<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { vaultApi } from '@/api'
import type { VaultGoal, VaultRecordType } from '@/types'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import VaultDialog from '@/components/VaultDialog.vue'

const store = useLedgerStore()
const manageOpen = ref(false)
const vaultDialogRef = ref<InstanceType<typeof VaultDialog>>()
const dialogGoalId = ref<number | undefined>(undefined)
const dialogRecordType = ref<VaultRecordType>(1)
const selectedGoalId = ref<number | null>(null)
const recordTypeFilter = ref<'all' | 1 | 2>('all')
const recordKeyword = ref('')
const recordsSection = ref<HTMLElement>()

const vault = computed(() => store.vault)
const goals = computed(() => vault.value?.goals ?? [])
const records = computed(() => vault.value?.records ?? [])
const totalBalance = computed(() => vault.value?.totalBalance ?? 0)
const goalAmount = computed(() => vault.value?.goalAmount ?? 0)
const progressRate = computed(() => vault.value?.progressRate ?? 0)
const clampedProgress = computed(() => Math.max(0, Math.min(100, progressRate.value)))
const totalRemaining = computed(() => Math.max(0, goalAmount.value - totalBalance.value))
const activeGoalCount = computed(() => goals.value.filter((g) => g.status !== 2).length)

const totalProgressColor = computed(() => {
  if (clampedProgress.value >= 80) return '#46637a'
  if (clampedProgress.value >= 30) return '#38332c'
  return '#d3a48c'
})

const selectedGoalName = computed(
  () => goals.value.find((g) => g.id === selectedGoalId.value)?.name ?? '',
)

const filteredRecords = computed(() => {
  const kw = recordKeyword.value.trim().toLowerCase()
  return records.value.filter((r) => {
    if (selectedGoalId.value !== null && r.goalId !== selectedGoalId.value) return false
    if (recordTypeFilter.value !== 'all' && r.type !== recordTypeFilter.value) return false
    if (kw) {
      const hay = `${r.goalName} ${r.sourceTag ?? ''} ${r.remark ?? ''} ${r.recordDate}`.toLowerCase()
      if (!hay.includes(kw)) return false
    }
    return true
  })
})

const filteredSummary = computed(() => {
  let totalIn = 0
  let totalOut = 0
  for (const r of filteredRecords.value) {
    if (r.type === 1) totalIn += r.amount
    else totalOut += r.amount
  }
  return {
    count: filteredRecords.value.length,
    totalIn: Number(totalIn.toFixed(2)),
    totalOut: Number(totalOut.toFixed(2)),
    net: Number((totalIn - totalOut).toFixed(2)),
  }
})

function splitDateStamp(dateStr: string): { year: string; month: string; day: string } {
  const [y = '', m = '', d = ''] = dateStr.split('-')
  return {
    year: y,
    month: m ? `${Number(m)}月` : '',
    day: d || '--',
  }
}

function toggleGoalFilter(goalId: number): void {
  selectedGoalId.value = selectedGoalId.value === goalId ? null : goalId
}

function openManage(goalId?: number, type: VaultRecordType = 1): void {
  dialogGoalId.value = goalId
  dialogRecordType.value = type
  manageOpen.value = true
}

function focusGoalRecords(goalId: number): void {
  selectedGoalId.value = goalId
  recordsSection.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function handleGoalCommand(command: string, goal: VaultGoal): void {
  if (command === 'records') {
    focusGoalRecords(goal.id)
  } else if (command === 'edit') {
    vaultDialogRef.value?.openEditGoal(goal)
  } else if (command === 'delete') {
    void removeGoal(goal)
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
    if (selectedGoalId.value === goal.id) {
      selectedGoalId.value = null
    }
    ElMessage.success('目标已删除')
    await store.refreshDashboard()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

onMounted(() => {
  // 错误提示由全局响应拦截器统一弹出
  void store.loadVaultSummary().catch(() => undefined)
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h1>小金库</h1>
        <p>心愿目标攒钱总览，点击心愿卡片即可存入、查找或删除</p>
      </div>
    </header>

    <div class="card vault-total-progress">
      <span class="vtp-label">合计进度</span>
      <div class="vtp-track">
        <div
          class="vtp-fill"
          :style="{ width: `${clampedProgress}%`, backgroundColor: totalProgressColor }"
        />
      </div>
      <span class="vtp-pct" :style="{ color: totalProgressColor }">
        {{ progressRate.toFixed(2) }}%
      </span>
    </div>

    <section class="vault-kpis">
      <article class="card vault-kpi is-hero">
        <div class="vault-kpi-top">
          <p class="vault-kpi-label">小金库总余额</p>
          <span class="vault-kpi-pill">{{ activeGoalCount }} 个进行中</span>
        </div>
        <p class="vault-kpi-value">¥{{ formatMoney(totalBalance) }}</p>
        <p class="vault-kpi-sub">共 {{ records.length }} 笔存取记录</p>
        <span class="vault-kpi-watermark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M19 7V5a2 2 0 0 0-2-2H5a2 2 0 0 0 0 4h14a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5" />
            <circle cx="16.5" cy="13" r="1" fill="currentColor" />
          </svg>
        </span>
      </article>
      <article class="card vault-kpi">
        <div class="vault-kpi-top">
          <p class="vault-kpi-label">目标总额</p>
        </div>
        <p class="vault-kpi-value">¥{{ formatMoney(goalAmount) }}</p>
        <p class="vault-kpi-sub">还差 ¥{{ formatMoney(totalRemaining) }} 达成全部目标</p>
        <span class="vault-kpi-watermark is-sand" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 3l2.2 5.4L20 10.6l-4.2 3.8 1.2 5.6L12 17l-5 3 1.2-5.6L4 10.6l5.8-2.2L12 3z" />
          </svg>
        </span>
      </article>
    </section>

    <section class="vault-section">
      <header class="vault-section-head">
        <h2>心愿目标</h2>
        <span class="vault-section-hint">点击心愿卡片可进行添加存入、查找流水与删除，或通过下方卡片新建目标</span>
      </header>

      <div class="vault-goal-grid">
        <article
          v-for="goal in goals"
          :key="goal.id"
          class="card vault-goal"
          :class="{ 'is-selected': selectedGoalId === goal.id }"
          @click="toggleGoalFilter(goal.id)"
        >
          <div class="vault-goal-head">
            <div class="vault-goal-name">
              <span
                class="vault-goal-icon"
                :style="{
                  color: goal.color || undefined,
                  background: goal.color ? `${goal.color}1f` : undefined,
                }"
              >
                <template v-if="goal.icon">{{ goal.icon }}</template>
                <svg
                  v-else
                  viewBox="0 0 24 24"
                  width="17"
                  height="17"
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
              <span class="vault-goal-title">{{ goal.name }}</span>
            </div>
            <div class="vault-goal-head-right" @click.stop>
              <span v-if="goal.progressRate >= 100" class="vault-achieved-stamp">✓ 心愿已达成</span>
              <el-tag v-else-if="goal.status === 2" type="info" size="small">已归档</el-tag>
              <el-dropdown trigger="click" @command="(cmd: string) => handleGoalCommand(cmd, goal)">
                <button type="button" class="vault-more-btn" aria-label="更多操作">
                  <svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor" aria-hidden="true">
                    <circle cx="5" cy="12" r="1.8" />
                    <circle cx="12" cy="12" r="1.8" />
                    <circle cx="19" cy="12" r="1.8" />
                  </svg>
                </button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="records">查找流水</el-dropdown-item>
                    <el-dropdown-item command="edit">编辑</el-dropdown-item>
                    <el-dropdown-item command="delete" divided style="color: var(--danger); font-weight: 600">
                      删除
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>

          <div class="vault-goal-body">
            <div class="vault-goal-info">
              <div class="vault-goal-balance-row">
                <span class="vault-goal-balance-label">已攒</span>
                <strong class="vault-goal-balance">¥{{ formatMoney(goal.balance) }}</strong>
              </div>
              <div class="vault-goal-meta">
                <span>目标 ¥{{ formatMoney(goal.targetAmount) }}</span>
                <span class="vgm-dot" aria-hidden="true">·</span>
                <span>还差 ¥{{ formatMoney(goal.remaining) }}</span>
              </div>

              <div class="vault-goal-progress">
                <el-progress
                  :percentage="Math.max(0, Math.min(100, goal.progressRate))"
                  :stroke-width="6"
                  :show-text="false"
                  :color="goal.progressRate >= 100 ? '#46637a' : goal.color || 'var(--brand)'"
                />
                <span class="vault-goal-rate">{{ goal.progressRate.toFixed(2) }}%</span>
              </div>
            </div>

            <!-- 存钱罐水位容器 -->
            <div class="vault-jar" aria-hidden="true">
              <div
                class="vault-jar-water"
                :style="{
                  height: `${Math.max(6, Math.min(100, goal.progressRate))}%`,
                  background: goal.progressRate >= 100 ? '#46637a' : goal.color || 'var(--brand)',
                }"
              />
              <span class="vault-jar-pct">{{ Math.round(Math.min(100, goal.progressRate)) }}%</span>
            </div>
          </div>

          <div class="vault-goal-foot">
            <span class="vault-goal-foot-hint">
              {{ goal.recordCount }} 笔存取 · 点击筛选流水
            </span>
            <div class="vault-goal-actions" @click.stop>
              <button
                type="button"
                class="vga-btn is-primary"
                :disabled="goal.status === 2"
                @click="openManage(goal.id, 1)"
              >
                + 存入
              </button>
              <button type="button" class="vga-btn" @click="openManage(goal.id, 2)">
                - 取出
              </button>
            </div>
          </div>
        </article>

        <button type="button" class="vault-goal-add" @click="vaultDialogRef?.openCreateGoal()">
          <span class="vault-goal-add-plus">+</span>
          <strong>新建心愿目标</strong>
          <span>添加一个新的攒钱心愿</span>
        </button>
      </div>
    </section>

    <section ref="recordsSection" class="vault-section">
      <header class="vault-section-head">
        <div class="vault-records-title">
          <h2>近期流水</h2>
          <button
            v-if="selectedGoalId !== null"
            type="button"
            class="vault-goal-chip"
            @click="selectedGoalId = null"
          >
            {{ selectedGoalName }} ×
          </button>
        </div>
        <div class="vault-records-tools">
          <el-input
            v-model="recordKeyword"
            size="small"
            clearable
            placeholder="查找目标 / 来源 / 备注"
            class="vault-search-input"
          />
          <div class="vault-filter-pills">
          <button
            type="button"
            class="vault-filter-pill"
            :class="{ 'is-active': recordTypeFilter === 'all' }"
            @click="recordTypeFilter = 'all'"
          >
            全部
          </button>
          <button
            type="button"
            class="vault-filter-pill"
            :class="{ 'is-active': recordTypeFilter === 1 }"
            @click="recordTypeFilter = 1"
          >
            仅看存入
          </button>
          <button
            type="button"
            class="vault-filter-pill"
            :class="{ 'is-active': recordTypeFilter === 2 }"
            @click="recordTypeFilter = 2"
          >
            仅看取出
          </button>
        </div>
        </div>
      </header>

      <div class="card vault-records">
        <div v-if="filteredRecords.length" class="vr-summary-bar">
          <span class="vr-summary-count">共 <strong>{{ filteredSummary.count }}</strong> 笔流水</span>
          <div class="vr-summary-metrics">
            <span class="vr-metric-pill is-in">
              累计存入 <strong>+¥{{ formatMoney(filteredSummary.totalIn) }}</strong>
            </span>
            <span v-if="filteredSummary.totalOut > 0" class="vr-metric-pill is-out">
              累计取出 <strong>-¥{{ formatMoney(filteredSummary.totalOut) }}</strong>
            </span>
            <span class="vr-metric-pill is-net">
              净入库
              <strong>
                {{ filteredSummary.net >= 0 ? '+' : '-' }}¥{{ formatMoney(Math.abs(filteredSummary.net)) }}
              </strong>
            </span>
          </div>
        </div>

        <ul v-if="filteredRecords.length" class="vr-feed">
          <li
            v-for="record in filteredRecords"
            :key="record.id"
            class="vr-item"
            :class="record.type === 1 ? 'is-in' : 'is-out'"
          >
            <!-- 左侧日期小块（顶部色带随存入/取出变色） -->
            <div class="vr-stamp" aria-hidden="true">
              <span class="vr-stamp-month">{{ splitDateStamp(record.recordDate).month }}</span>
              <strong class="vr-stamp-day">{{ splitDateStamp(record.recordDate).day }}</strong>
            </div>

            <!-- 中间主体：干净的目标名 + 来源 + 备注，无冗余文字/符号标签 -->
            <div class="vr-main">
              <div class="vr-top-row">
                <button
                  type="button"
                  class="vr-goal-link"
                  :title="`按「${record.goalName}」筛选`"
                  @click="toggleGoalFilter(record.goalId)"
                >
                  <span class="vr-goal-name">{{ record.goalName }}</span>
                </button>
                <span v-if="record.sourceTag" class="vr-sep" aria-hidden="true">·</span>
                <span v-if="record.sourceTag" class="vr-source-text">{{ record.sourceTag }}</span>
              </div>
              <p v-if="record.remark" class="vr-remark">{{ record.remark }}</p>
            </div>

            <!-- 右侧纯色大号金额（蓝=存入，砖红=取出） -->
            <div class="vr-amount-col">
              <span class="vr-amount" :class="record.type === 1 ? 'vault-amount-in' : 'vault-amount-out'">
                {{ record.type === 1 ? '+' : '-' }}¥{{ formatMoney(record.amount) }}
              </span>
            </div>
          </li>
        </ul>

        <el-empty v-if="!filteredRecords.length" description="还没有小金库流水" />
      </div>
    </section>

    <VaultDialog
      ref="vaultDialogRef"
      v-model="manageOpen"
      :initial-goal-id="dialogGoalId"
      :initial-type="dialogRecordType"
    />
  </div>
</template>

<style scoped>
.vault-total-progress {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 18px;
  margin-bottom: 14px;
}

.vtp-label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-soft);
  white-space: nowrap;
}

.vtp-track {
  flex: 1;
  height: 10px;
  border-radius: 999px;
  background: var(--surface-soft);
  overflow: hidden;
}

.vtp-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 0.35s ease, background-color 0.25s ease;
}

.vtp-pct {
  min-width: 56px;
  text-align: right;
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.vault-kpis {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.vault-kpi {
  position: relative;
  padding: 18px 20px;
  min-width: 0;
  overflow: hidden;
}

.vault-kpi-watermark {
  position: absolute;
  right: 18px;
  bottom: 16px;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--brand-soft);
  color: var(--brand);
  opacity: 0.72;
  pointer-events: none;
}

.vault-kpi-watermark.is-sand {
  background: var(--butter-soft);
  color: var(--butter-ink);
}

.vault-kpi.is-hero {
  border-color: var(--brand-line);
}

.vault-kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.vault-kpi-pill {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-size: 11px;
  font-weight: 600;
}

.vault-kpi-sub {
  margin-top: 8px;
  font-size: 12px;
  color: var(--muted);
}

.vault-kpi-label {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--muted);
}

.vault-kpi-value {
  margin-top: 10px;
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.15;
  letter-spacing: -0.03em;
  color: var(--ink);
  font-variant-numeric: tabular-nums lining-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.vault-section {
  margin-top: 26px;
}

.vault-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.vault-section-head h2 {
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.vault-section-hint {
  font-size: 12px;
  color: var(--muted);
}

.vault-goal-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.vault-goal {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 18px 20px;
  min-width: 0;
  background: var(--surface);
  cursor: pointer;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.vault-goal:hover {
  border-color: var(--brand-line);
}

.vault-goal.is-selected {
  border-color: var(--brand);
  box-shadow: 0 0 0 3px var(--brand-soft);
}

.vault-achieved-stamp {
  padding: 2px 8px;
  border-radius: 6px;
  border: 1.5px dashed var(--success);
  background: var(--success-soft);
  color: var(--success);
  font-size: 11px;
  font-weight: 700;
  transform: rotate(-3deg);
  white-space: nowrap;
}

.vault-goal-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.vault-goal-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.vault-jar {
  position: relative;
  width: 46px;
  height: 60px;
  flex-shrink: 0;
  border-radius: 10px 10px 15px 15px;
  border: 1.5px solid var(--line);
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.9) 0%, var(--surface-soft) 100%);
  box-shadow: inset 0 1px 4px rgba(15, 23, 42, 0.06);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.vault-jar::before {
  content: '';
  position: absolute;
  top: -1px;
  left: 9px;
  right: 9px;
  height: 5px;
  border-radius: 0 0 4px 4px;
  background: var(--line);
  z-index: 3;
}

.vault-jar::after {
  content: '';
  position: absolute;
  top: 10px;
  bottom: 10px;
  left: 6px;
  width: 4px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  z-index: 2;
  pointer-events: none;
}

.vault-jar-water {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  opacity: 0.3;
  border-top: 2px solid rgba(255, 255, 255, 0.75);
  transition: height 0.45s cubic-bezier(0.22, 1, 0.36, 1);
}

.vault-jar-pct {
  position: relative;
  z-index: 1;
  font-size: 10.5px;
  font-weight: 700;
  color: var(--ink-soft);
  font-variant-numeric: tabular-nums;
}

.vault-goal-add {
  border: 1.5px dashed var(--line);
  border-radius: var(--radius);
  background: transparent;
  padding: 18px 20px;
  min-height: 146px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  gap: 6px;
  cursor: pointer;
  transition: border-color 0.16s ease, background-color 0.16s ease, transform 0.16s ease, box-shadow 0.16s ease;
}

.vault-goal-add:hover {
  border-color: var(--brand);
  background: var(--brand-soft);
  transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(56, 51, 44, 0.1);
}

.vault-goal-add-plus {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand);
  font-size: 18px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.vault-goal-add strong {
  font-size: 13.5px;
  color: var(--ink);
}

.vault-goal-add span:last-child {
  font-size: 12px;
  color: var(--muted);
}

.vault-filter-pills {
  display: inline-flex;
  padding: 3px;
  border-radius: 9px;
  background: var(--surface-soft);
  gap: 2px;
}

.vault-filter-pill {
  padding: 4px 11px;
  border: none;
  border-radius: 7px;
  background: transparent;
  font-size: 12px;
  font-weight: 500;
  color: var(--muted);
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.vault-filter-pill.is-active {
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 1px 2px rgba(9, 9, 11, 0.06);
}

.vault-goal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.vault-goal-name {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.vault-goal-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex: none;
  border-radius: 9px;
  background: var(--brand-soft);
  font-size: 17px;
}

.vault-goal-title {
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vault-goal-balance-row {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.vault-goal-balance-label {
  font-size: 12px;
  color: var(--muted);
}

.vault-goal-balance {
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.02em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.vault-goal-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 6px;
  font-size: 12px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.vgm-dot {
  opacity: 0.5;
}

.vault-goal-progress {
  display: flex;
  align-items: center;
  gap: 10px;
}

.vault-goal-progress :deep(.el-progress) {
  flex: 1;
  min-width: 0;
}

.vault-goal-rate {
  font-size: 12px;
  font-weight: 600;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

@media (max-width: 560px) {
  .vault-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .vault-kpi {
    padding: 14px;
  }

  .vault-kpi-value {
    margin-top: 6px;
    font-size: 19px;
  }

  .vault-goal-grid {
    grid-template-columns: 1fr;
    gap: 12px;
  }
}

.vault-empty {
  padding: 8px;
}

.vault-records {
  padding: 0;
  overflow: hidden;
}

.vr-summary-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 16px;
  padding: 12px 18px;
  background: var(--surface-soft);
  border-bottom: 1px solid var(--line);
}

.vr-summary-count {
  font-size: 12px;
  color: var(--muted);
}

.vr-summary-count strong {
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.vr-summary-metrics {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.vr-metric-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.vr-metric-pill strong {
  font-weight: 700;
}

.vr-metric-pill.is-in {
  background: var(--brand-soft);
  border: 1px solid var(--brand-line);
  color: var(--brand-dark);
}

.vr-metric-pill.is-out {
  background: var(--danger-soft);
  border: 1px solid rgba(180, 83, 60, 0.28);
  color: var(--danger);
}

.vr-metric-pill.is-net {
  background: var(--butter-soft);
  border: 1px solid var(--butter-line);
  color: var(--ink);
}

.vr-feed {
  list-style: none;
  margin: 0;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.vr-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 18px 12px 16px;
  border: 1px solid var(--line-soft);
  border-left-width: 3.5px;
  border-radius: 10px;
  background: var(--surface);
  transition: background-color 0.16s ease, border-color 0.16s ease, transform 0.16s ease, box-shadow 0.16s ease;
}

/* 通过整行语义色彩区分存入（钢笔暮蓝）与取出（暖砖红） */
.vr-item.is-in {
  border-left-color: var(--brand);
  background: linear-gradient(90deg, rgba(53, 104, 145, 0.085) 0%, rgba(53, 104, 145, 0.025) 38%, var(--surface) 100%);
}

.vr-item.is-in:hover {
  border-color: var(--brand-line);
  border-left-color: var(--brand);
  background: linear-gradient(90deg, rgba(53, 104, 145, 0.13) 0%, rgba(53, 104, 145, 0.045) 45%, var(--surface) 100%);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px -8px rgba(53, 104, 145, 0.24);
}

.vr-item.is-out {
  border-left-color: var(--danger);
  background: linear-gradient(90deg, rgba(180, 83, 60, 0.095) 0%, rgba(180, 83, 60, 0.03) 38%, var(--surface) 100%);
}

.vr-item.is-out:hover {
  border-color: rgba(180, 83, 60, 0.34);
  border-left-color: var(--danger);
  background: linear-gradient(90deg, rgba(180, 83, 60, 0.145) 0%, rgba(180, 83, 60, 0.05) 45%, var(--surface) 100%);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px -8px rgba(180, 83, 60, 0.24);
}

html[data-theme='dark'] .vr-item.is-in {
  background: linear-gradient(90deg, rgba(140, 184, 219, 0.14) 0%, rgba(140, 184, 219, 0.04) 42%, var(--surface) 100%);
}

html[data-theme='dark'] .vr-item.is-out {
  background: linear-gradient(90deg, rgba(212, 118, 95, 0.15) 0%, rgba(212, 118, 95, 0.04) 42%, var(--surface) 100%);
}

.vr-stamp {
  width: 42px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 9px;
  border: 1px solid var(--line);
  background: var(--surface);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 4px;
}

.vr-stamp-month {
  width: 100%;
  padding: 2px 0;
  text-align: center;
  font-size: 10px;
  font-weight: 600;
  line-height: 1.2;
}

.vr-item.is-in .vr-stamp {
  border-color: var(--brand-line);
}

.vr-item.is-in .vr-stamp-month {
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.vr-item.is-out .vr-stamp {
  border-color: rgba(180, 83, 60, 0.3);
}

.vr-item.is-out .vr-stamp-month {
  background: var(--danger-soft);
  color: var(--danger);
}

.vr-stamp-day {
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.vr-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.vr-top-row {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px;
}

.vr-goal-link {
  display: inline-flex;
  align-items: center;
  padding: 0;
  border: none;
  background: transparent;
  font-family: inherit;
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
  cursor: pointer;
}

.vr-goal-link:hover .vr-goal-name {
  color: var(--brand);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.vr-sep {
  color: var(--muted-soft);
  font-size: 12px;
}

.vr-source-text {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--muted);
}

.vr-remark {
  margin: 0;
  font-size: 12px;
  line-height: 1.45;
  color: var(--muted-soft);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vr-amount-col {
  flex-shrink: 0;
  text-align: right;
}

.vr-amount {
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 640px) {
  .vr-summary-bar {
    padding: 10px 12px;
  }

  .vr-feed {
    padding: 8px;
  }

  .vr-item {
    gap: 10px;
    padding: 10px 12px;
  }

  .vr-amount {
    font-size: 15px;
  }
}

.vault-amount-in {
  color: var(--success);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.vault-amount-out {
  color: var(--danger);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.vault-goal-head-right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.vault-more-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 8px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.16s ease, background-color 0.15s ease, color 0.15s ease;
}

.vault-more-btn:hover {
  background: var(--surface-soft);
  color: var(--ink);
}

.vault-goal-foot {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 36px;
  padding-top: 10px;
  border-top: 1px dashed var(--line-soft);
}

.vault-goal-foot-hint {
  font-size: 12px;
  color: var(--muted);
  transition: opacity 0.16s ease;
}

.vault-goal-actions {
  position: absolute;
  left: 0;
  right: 0;
  top: 10px;
  bottom: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.16s ease;
}

.vault-goal:hover .vault-goal-foot-hint,
.vault-goal:focus-within .vault-goal-foot-hint {
  opacity: 0;
}

.vault-goal:hover .vault-more-btn,
.vault-goal:focus-within .vault-more-btn,
.vault-goal:hover .vault-goal-actions,
.vault-goal:focus-within .vault-goal-actions {
  opacity: 1;
  pointer-events: auto;
}

@media (hover: none) {
  .vault-goal-foot-hint {
    opacity: 0;
  }

  .vault-more-btn,
  .vault-goal-actions {
    opacity: 1;
    pointer-events: auto;
  }
}

.vga-btn {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}

.vga-btn:hover:not(:disabled) {
  border-color: var(--ink);
  color: var(--ink);
}

.vga-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.vga-btn.is-primary {
  border-color: var(--btn-primary-bg);
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.vga-btn.is-primary:hover:not(:disabled) {
  opacity: 0.88;
  color: var(--btn-primary-ink);
}

.vga-btn.is-danger {
  margin-left: auto;
  border-color: rgba(180, 83, 60, 0.34);
  color: var(--danger);
  background: var(--danger-soft);
}

.vga-btn.is-danger:hover {
  border-color: var(--danger);
  background: var(--danger-soft);
  color: var(--danger);
}

.vault-records-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.vault-goal-chip {
  padding: 2px 10px;
  border-radius: 999px;
  border: 1px solid var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.vault-records-tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.vault-search-input {
  width: 200px;
}
</style>

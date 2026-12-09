<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import VaultDialog from '@/components/VaultDialog.vue'

const store = useLedgerStore()
const manageOpen = ref(false)

const vault = computed(() => store.vault)
const goals = computed(() => vault.value?.goals ?? [])
const records = computed(() => vault.value?.records ?? [])
const totalBalance = computed(() => vault.value?.totalBalance ?? 0)
const goalAmount = computed(() => vault.value?.goalAmount ?? 0)
const progressRate = computed(() => vault.value?.progressRate ?? 0)
const lastMonthSurplus = computed(() => vault.value?.lastMonthSurplus ?? 0)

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
        <p>心愿目标攒钱总览，存入取出在管理弹窗中完成</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="manageOpen = true">管理小金库</el-button>
      </div>
    </header>

    <section class="vault-kpis">
      <article class="card vault-kpi">
        <p class="vault-kpi-label">小金库总余额</p>
        <p class="vault-kpi-value">¥{{ formatMoney(totalBalance) }}</p>
      </article>
      <article class="card vault-kpi">
        <p class="vault-kpi-label">目标总额</p>
        <p class="vault-kpi-value">¥{{ formatMoney(goalAmount) }}</p>
      </article>
      <article class="card vault-kpi">
        <p class="vault-kpi-label">合计进度</p>
        <p class="vault-kpi-value">{{ progressRate.toFixed(2) }}%</p>
      </article>
      <article class="card vault-kpi">
        <p class="vault-kpi-label">上月未转入结余</p>
        <p class="vault-kpi-value">¥{{ formatMoney(lastMonthSurplus) }}</p>
      </article>
    </section>

    <section class="vault-section">
      <header class="vault-section-head">
        <h2>心愿目标</h2>
        <span class="vault-section-hint">每个目标独立记账，取出仅扣减对应目标余额</span>
      </header>

      <div v-if="goals.length" class="vault-goal-grid">
        <article v-for="goal in goals" :key="goal.id" class="card vault-goal">
          <div class="vault-goal-head">
            <div class="vault-goal-name">
              <span
                class="vault-goal-icon"
                :style="{
                  color: goal.color || undefined,
                  background: goal.color ? `${goal.color}1f` : undefined,
                }"
              >
                {{ goal.icon || '🎯' }}
              </span>
              <span class="vault-goal-title">{{ goal.name }}</span>
            </div>
            <el-tag v-if="goal.status === 2" type="info" size="small">已归档</el-tag>
          </div>

          <div class="vault-goal-meta">
            <span>目标 ¥{{ formatMoney(goal.targetAmount) }}</span>
            <span>已攒 ¥{{ formatMoney(goal.balance) }}</span>
            <span>还差 ¥{{ formatMoney(goal.remaining) }}</span>
          </div>

          <div class="vault-goal-progress">
            <el-progress
              :percentage="Math.max(0, Math.min(100, goal.progressRate))"
              :stroke-width="6"
              :show-text="false"
              :color="goal.color || 'var(--brand)'"
            />
            <span class="vault-goal-rate">{{ goal.progressRate.toFixed(2) }}%</span>
          </div>
        </article>
      </div>

      <div v-else class="card vault-empty">
        <el-empty description="还没有心愿目标" />
      </div>
    </section>

    <section class="vault-section">
      <header class="vault-section-head">
        <h2>近期流水</h2>
        <span class="vault-section-hint">跨目标汇总，按记录日期倒序</span>
      </header>

      <div class="card vault-records">
        <el-table v-if="records.length" :data="records" size="small">
          <el-table-column prop="recordDate" label="日期" width="110" />
          <el-table-column prop="goalName" label="目标" min-width="130" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              <el-tag :type="row.type === 1 ? 'success' : 'warning'" size="small">
                {{ row.type === 1 ? '存入' : '取出' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sourceTag" label="来源" min-width="130" />
          <el-table-column label="金额" width="130" align="right">
            <template #default="{ row }">
              <span :class="row.type === 1 ? 'vault-amount-in' : 'vault-amount-out'">
                {{ row.type === 1 ? '+' : '-' }}¥{{ formatMoney(row.amount) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        </el-table>

        <div v-if="records.length" class="vault-records-mobile">
          <article v-for="record in records" :key="record.id" class="vault-record-card">
            <div class="vault-record-head">
              <span class="vault-record-goal">{{ record.goalName }}</span>
              <span :class="record.type === 1 ? 'vault-amount-in' : 'vault-amount-out'">
                {{ record.type === 1 ? '+' : '-' }}¥{{ formatMoney(record.amount) }}
              </span>
            </div>
            <div class="vault-record-meta">
              <span>{{ record.recordDate }}</span>
              <span v-if="record.sourceTag">{{ record.sourceTag }}</span>
              <el-tag :type="record.type === 1 ? 'success' : 'warning'" size="small">
                {{ record.type === 1 ? '存入' : '取出' }}
              </el-tag>
            </div>
            <p v-if="record.remark" class="vault-record-remark">{{ record.remark }}</p>
          </article>
        </div>

        <el-empty v-if="!records.length" description="还没有小金库流水" />
      </div>
    </section>

    <VaultDialog v-model="manageOpen" />
  </div>
</template>

<style scoped>
.vault-kpis {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 14px;
}

.vault-kpi {
  padding: 18px 20px;
  min-width: 0;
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
  background: linear-gradient(180deg, #ffffff 0%, #fffdf8 100%);
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.vault-goal:hover {
  border-color: var(--brand-line);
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
  border-radius: 10px;
  background: #f3eee2;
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

.vault-goal-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  font-size: 12.5px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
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
  padding: 6px 8px;
  overflow: hidden;
}

.vault-records-mobile {
  display: none;
}

.vault-record-card {
  padding: 12px 8px;
  border-bottom: 1px solid var(--line-soft);
}

.vault-record-card:last-child {
  border-bottom: 0;
}

.vault-record-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.vault-record-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  margin-top: 6px;
  font-size: 12px;
  color: var(--muted);
}

.vault-record-remark {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 560px) {
  .vault-records {
    padding: 4px;
  }

  .vault-records :deep(.el-table) {
    display: none;
  }

  .vault-records-mobile {
    display: block;
  }
}

.vault-amount-in {
  color: #2f7d4f;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.vault-amount-out {
  color: #b4423a;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
</style>

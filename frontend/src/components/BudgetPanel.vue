<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useLedgerStore } from '@/stores/ledger'
import { ALERT_LABELS, ALERT_TAG_TYPES, formatMoney } from '@/utils/format'
import { chartPalette } from '@/utils/palette'

const store = useLedgerStore()
const dialogVisible = ref(false)
const saving = ref(false)
const amount = ref(1500)

const budget = computed(() => store.budget)
const status = computed(() => budget.value?.alertLevel ?? 'NONE')
const percent = computed(() => Math.min(100, Math.max(0, budget.value?.usageRate ?? 0)))
const barColor = computed(() => {
  if (status.value === 'EXCEEDED') return chartPalette.accent
  if (status.value === 'WARNING') return chartPalette.amber
  return chartPalette.brand
})

function openDialog(): void {
  amount.value = budget.value?.hasBudget ? budget.value.budgetAmount : 1500
  dialogVisible.value = true
}

async function save(): Promise<void> {
  if (!amount.value || amount.value <= 0) {
    ElMessage.warning('预算金额需大于 0')
    return
  }
  saving.value = true
  try {
    await store.saveBudget(amount.value)
    ElMessage.success('预算已更新')
    dialogVisible.value = false
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="budget-panel">
    <div class="budget-head">
      <div>
        <p class="muted small">本月预算</p>
        <p class="budget-amount">
          <template v-if="budget?.hasBudget">¥{{ formatMoney(budget.budgetAmount) }}</template>
          <template v-else>未设置</template>
        </p>
      </div>
      <el-tag :type="ALERT_TAG_TYPES[status]" effect="light" round>{{ ALERT_LABELS[status] }}</el-tag>
    </div>

    <template v-if="budget?.hasBudget">
      <el-progress
        :percentage="percent"
        :stroke-width="10"
        :show-text="false"
        :color="barColor"
        class="budget-progress"
      />
      <div class="budget-meta">
        <span>已用 ¥{{ formatMoney(budget.usedAmount) }}</span>
        <span>{{ budget.usageRate.toFixed(2) }}%</span>
      </div>
      <div class="budget-stats">
        <div>
          <p class="stat-label">剩余</p>
          <p class="stat-value" :class="{ 'is-negative': (budget.remainingAmount ?? 0) < 0 }">
            ¥{{ formatMoney(budget.remainingAmount) }}
          </p>
        </div>
        <div>
          <p class="stat-label">日均可用</p>
          <p class="stat-value">¥{{ formatMoney(budget.dailyAvailable) }}</p>
        </div>
      </div>
      <p v-if="budget.remainingAmount < 0" class="budget-warning">
        已超支 ¥{{ formatMoney(-budget.remainingAmount) }}，建议收紧非必要开销。
      </p>
      <p v-else class="muted small">
        按剩余天数计算，今天起每天可花 ¥{{ formatMoney(budget.dailyAvailable) }}。
      </p>
    </template>

    <div v-else class="budget-empty">
      <p>设置一个月度预算，我会按天计算可用额度并在超支前提醒你。</p>
    </div>

    <el-button class="budget-action" :type="budget?.hasBudget ? 'default' : 'primary'" @click="openDialog">
      {{ budget?.hasBudget ? '调整预算' : '设置预算' }}
    </el-button>

    <el-dialog v-model="dialogVisible" title="设置月度预算" width="380px">
      <el-form label-position="top">
        <el-form-item :label="`${store.month} 预算总额（元）`">
          <el-input-number v-model="amount" :min="0.01" :max="99999999.99" :precision="2" :step="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

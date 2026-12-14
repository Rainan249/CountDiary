<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { BudgetSuggestion } from '@/types'
import { aiApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { getToken } from '@/utils/token'

const props = defineProps<{ active?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const store = useLedgerStore()
const amount = ref(1500)
const saving = ref(false)
const aiLoading = ref(false)
const suggestion = ref<BudgetSuggestion | null>(null)
let budgetSeq = 0
let suggestionSeq = 0

watch(
  () => props.active,
  (active) => {
    if (active && getToken()) void syncAmount()
  },
  { immediate: true },
)

watch(
  () => store.month,
  () => {
    suggestionSeq += 1
    suggestion.value = null
    aiLoading.value = false
    if (props.active && getToken()) void syncAmount()
  },
)

/** 回填已保存额度：直接从预算接口取当前月份，避免整页加载时 store 尚未就绪导致回落默认值 */
async function syncAmount(): Promise<void> {
  const seq = ++budgetSeq
  const targetMonth = store.month
  suggestionSeq += 1
  suggestion.value = null
  aiLoading.value = false
  try {
    await store.loadBudget()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
    return
  }
  if (seq !== budgetSeq || targetMonth !== store.month) return
  amount.value = store.budget?.hasBudget ? store.budget.budgetAmount : 1500
}

async function recommend(): Promise<void> {
  const seq = ++suggestionSeq
  const targetMonth = store.month
  aiLoading.value = true
  suggestion.value = null
  try {
    const result = await aiApi.suggestBudget({ targetMonth })
    if (seq !== suggestionSeq || targetMonth !== store.month) return
    suggestion.value = result
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    if (seq === suggestionSeq && targetMonth === store.month) {
      aiLoading.value = false
    }
  }
}

function applySuggestion(): void {
  if (!suggestion.value || suggestion.value.targetMonth !== store.month) return
  amount.value = suggestion.value.totalSuggested
  ElMessage.success('已带入 AI 建议总额，可按需微调后保存')
}

async function save(): Promise<void> {
  if (!amount.value || amount.value <= 0) {
    ElMessage.warning('生活费额度需大于 0')
    return
  }
  saving.value = true
  try {
    await store.saveBudget(amount.value)
    ElMessage.success('本月生活费额度已更新')
    emit('close')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="budget-panel">
    <div class="budget-intro">
      <div class="budget-intro-copy">
        <strong>{{ store.month }} 生活费额度</strong>
        <p>AI 推荐会参考近 6 个月各分类开销，给出分类建议及合计总额，可一键带入后微调。</p>
      </div>
      <el-button class="ai-budget-btn" :loading="aiLoading" @click="recommend">
        <svg
          v-if="!aiLoading"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linecap="round"
          stroke-linejoin="round"
          aria-hidden="true"
        >
          <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
          <path d="M18.5 15.5 19.2 18l2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.5Z" />
        </svg>
        {{ aiLoading ? 'AI 分析中…' : 'AI 推荐' }}
      </el-button>
    </div>

    <el-form label-position="top">
      <el-form-item :label="`${store.month} 生活费额度（元）`">
        <el-input-number
          v-model="amount"
          :min="0.01"
          :max="99999999.99"
          :precision="2"
          :step="100"
        />
      </el-form-item>
    </el-form>

    <div v-if="suggestion" class="budget-suggestion">
      <div class="budget-suggestion-head">
        <div>
          <strong>{{ suggestion.summary }}</strong>
          <p>
            基于近 {{ suggestion.historyMonths }} 个月账单 · 建议合计
            <b>¥{{ formatMoney(suggestion.totalSuggested) }}</b>
          </p>
        </div>
        <el-button type="primary" link @click="applySuggestion">一键带入总额</el-button>
      </div>

      <div class="budget-suggestion-list">
        <div
          v-for="item in suggestion.categories"
          :key="item.categoryId"
          class="budget-suggestion-item"
        >
          <span class="budget-category-dot" :style="{ background: item.color }"></span>
          <div class="budget-suggestion-copy">
            <div class="budget-suggestion-line">
              <span class="budget-category-name">{{ item.categoryName }}</span>
              <span class="budget-category-avg">月均 ¥{{ formatMoney(item.averageMonthlyAmount) }}</span>
              <strong>¥{{ formatMoney(item.suggestedAmount) }}</strong>
            </div>
            <p>{{ item.reason }}</p>
          </div>
        </div>
      </div>
    </div>

    <div class="panel-actions">
      <el-button @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </div>
  </div>
</template>

<style scoped>
.budget-intro {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
}

.budget-intro-copy {
  min-width: 0;
}

.budget-intro-copy strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.budget-intro-copy p {
  margin-top: 4px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--muted);
}

.ai-budget-btn {
  flex-shrink: 0;
  border-color: var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}

.ai-budget-btn:hover,
.ai-budget-btn:focus-visible {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.ai-budget-btn :deep(svg) {
  width: 14px;
  height: 14px;
  margin-right: 5px;
}

.budget-suggestion {
  margin-top: 4px;
  padding: 14px 16px;
  border: 1px solid var(--brand-line);
  border-radius: 10px;
  background: var(--surface-soft);
}

.budget-suggestion-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--line);
}

.budget-suggestion-head strong {
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--ink);
}

.budget-suggestion-head p {
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--muted);
}

.budget-suggestion-head b {
  color: var(--brand-dark);
  font-variant-numeric: tabular-nums;
}

.budget-suggestion-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 260px;
  margin-top: 10px;
  padding-right: 4px;
  overflow-y: auto;
}

.budget-suggestion-item {
  display: flex;
  align-items: flex-start;
  gap: 9px;
}

.budget-category-dot {
  width: 8px;
  height: 8px;
  flex-shrink: 0;
  margin-top: 5px;
  border-radius: 50%;
}

.budget-suggestion-copy {
  flex: 1;
  min-width: 0;
}

.budget-suggestion-line {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.budget-category-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-soft);
}

.budget-category-avg {
  font-size: 10.5px;
  color: var(--muted-soft);
  font-variant-numeric: tabular-nums;
}

.budget-suggestion-line strong {
  margin-left: auto;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--brand-dark);
  font-variant-numeric: tabular-nums;
}

.budget-suggestion-copy p {
  margin-top: 2px;
  font-size: 10.5px;
  line-height: 1.55;
  color: var(--muted);
}
</style>

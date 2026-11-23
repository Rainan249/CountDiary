<script setup lang="ts">
import { computed } from 'vue'
import { useLedgerStore } from '@/stores/ledger'
import { monthLabel } from '@/utils/date'
import { formatMoney } from '@/utils/format'

interface CategoryRow {
  categoryId: number
  categoryName: string
  color: string
  totalAmount: number
  count: number
  expenseRatio: number
  budgetRatio: number | null
}

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()

const rows = computed<CategoryRow[]>(() => {
  const rankingMap = new Map(store.ranking.map((item) => [item.categoryId, item]))
  const hasBudget = store.budget?.hasBudget ?? false
  return store.expenseCategories
    .map((category) => {
      const ranking = rankingMap.get(category.id)
      return {
        categoryId: category.id,
        categoryName: category.name,
        color: category.color,
        totalAmount: ranking?.totalAmount ?? 0,
        count: ranking?.count ?? 0,
        expenseRatio: ranking?.expenseRatio ?? 0,
        budgetRatio: ranking ? ranking.budgetRatio : hasBudget ? 0 : null,
      }
    })
    .sort((a, b) => b.totalAmount - a.totalAmount)
})

const spentCount = computed(() => rows.value.filter((item) => item.totalAmount > 0).length)
const totalExpense = computed(() => store.overview?.totalExpense ?? 0)
</script>

<template>
  <el-drawer v-model="visible" size="min(520px, 100vw)" :with-header="false" class="category-drawer">
    <div class="category-detail-shell">
      <header class="category-detail-head">
        <div>
          <h3>分类消耗明细</h3>
          <p>{{ monthLabel(store.month) }} · 全部 {{ rows.length }} 个支出分类</p>
        </div>
        <el-button link @click="visible = false">关闭</el-button>
      </header>

      <div class="category-detail-summary">
        <div>
          <span>本月总支出</span>
          <strong>¥{{ formatMoney(totalExpense) }}</strong>
        </div>
        <div>
          <span>有消费分类</span>
          <strong>{{ spentCount }} / {{ rows.length }}</strong>
        </div>
      </div>

      <div class="category-detail-list">
        <div class="category-detail-grid category-detail-labels">
          <span>分类</span>
          <span>金额</span>
          <span>笔数</span>
          <span>支出占比</span>
          <span>预算占比</span>
        </div>

        <div
          v-for="row in rows"
          :key="row.categoryId"
          class="category-detail-grid category-detail-row"
        >
          <div class="category-detail-name">
            <span class="dot" :style="{ background: row.color }" />
            <span class="category-detail-name-text">{{ row.categoryName }}</span>
          </div>
          <span class="category-detail-amount">¥{{ formatMoney(row.totalAmount) }}</span>
          <span class="category-detail-meta">{{ row.count }} 笔</span>
          <span class="category-detail-ratio" data-label="支出占比">
            {{ row.expenseRatio.toFixed(1) }}%
          </span>
          <span class="category-detail-ratio" data-label="预算占比">
            {{ row.budgetRatio === null ? '—' : `${row.budgetRatio.toFixed(1)}%` }}
          </span>
        </div>

        <el-empty v-if="!rows.length" description="暂无分类数据" :image-size="64" />
      </div>

      <footer class="category-detail-foot">
        预算占比按 {{ monthLabel(store.month) }} 月度总预算计算
      </footer>
    </div>
  </el-drawer>
</template>

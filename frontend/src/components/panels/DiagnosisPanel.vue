<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi, analyticsApi } from '@/api'
import type { DiagnosisReport, MonthlyInsights } from '@/types'
import { useLedgerStore } from '@/stores/ledger'
import { formatMoney } from '@/utils/format'
import { monthLabel } from '@/utils/date'
import { renderMarkdown } from '@/utils/markdown'
import { getToken } from '@/utils/token'

const props = defineProps<{ active?: boolean }>()
const store = useLedgerStore()
const report = ref<DiagnosisReport | null>(null)
const insights = ref<MonthlyInsights | null>(null)
const loading = ref(false)
const generating = ref(false)
let requestSeq = 0

const html = computed(() => (report.value ? renderMarkdown(report.value.content) : ''))

const persona = computed(() => {
  const overview = store.overview
  const topCat = store.ranking[0]
  const total = overview?.totalExpense ?? 0
  const zeroDays = overview?.zeroExpenseDays ?? 0
  const latteAmount = insights.value?.latteAmount ?? 0
  const milkTeaCups = Math.max(0, Math.round(latteAmount / 15))

  let title = '精打细算生活家'
  let stamp = '消费稳健'
  let tip = '收支节奏平衡，保持每天记一笔的好习惯'

  if (zeroDays >= 10) {
    title = '克制攒钱选手'
    stamp = '自律达人'
    tip = `本月已有 ${zeroDays} 天零消费，自律度拉满`
  } else if (topCat?.categoryName === '餐饮美食') {
    title = '食堂忠实守护者'
    stamp = '干饭冠军'
    tip = '把生活费稳稳花在好好吃饭上，不亏待胃'
  } else if (topCat?.categoryName === '零食饮料') {
    title = '奶茶咖啡续命人'
    stamp = '快乐水担当'
    tip = '早八和熬夜全靠饮品撑着，记得留意小额频次'
  } else if (topCat?.categoryName === '人情社交') {
    title = '校园社交人气王'
    stamp = '聚会焦点'
    tip = '和室友朋友互动满满，拼单垫付记得及时 AA'
  } else if (topCat?.categoryName === '学习资料') {
    title = '书香投资学霸'
    stamp = '自我增值'
    tip = '花在教材和学习上的每一笔都是稳赚不赔'
  }

  return {
    title,
    stamp,
    tip,
    total,
    zeroDays,
    milkTeaCups,
    latteCount: insights.value?.latteCount ?? 0,
    topCategoryName: topCat?.categoryName ?? '暂无消费',
    topCategoryAmount: topCat?.totalAmount ?? 0,
  }
})

function downloadPersonaCard(): void {
  const p = persona.value
  const canvas = document.createElement('canvas')
  const scale = 2
  const w = 720
  const h = 340
  canvas.width = w * scale
  canvas.height = h * scale
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.scale(scale, scale)

  // 背景与卡片边框（Butter Hatch 暖纸手账卡）
  ctx.fillStyle = '#F0EAD8'
  ctx.fillRect(0, 0, w, h)
  ctx.fillStyle = '#FDFCF7'
  ctx.strokeStyle = '#D9D2BD'
  ctx.lineWidth = 2
  ctx.beginPath()
  ctx.roundRect(18, 18, w - 36, h - 36, 20)
  ctx.fill()
  ctx.stroke()

  // 顶部标签与月份
  ctx.fillStyle = '#F8E098'
  ctx.beginPath()
  ctx.roundRect(42, 42, 146, 28, 14)
  ctx.fill()
  ctx.fillStyle = '#222322'
  ctx.font = '600 13px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.fillText('COUNTDIARY · 体检卡', 54, 61)

  ctx.fillStyle = '#696457'
  ctx.font = '500 13px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.fillText(monthLabel(store.month), 202, 61)

  // 右上角印章
  ctx.save()
  ctx.translate(610, 74)
  ctx.rotate(-0.08)
  ctx.strokeStyle = '#46637A'
  ctx.lineWidth = 2
  ctx.setLineDash([4, 3])
  ctx.strokeRect(-54, -18, 108, 36)
  ctx.setLineDash([])
  ctx.fillStyle = '#46637A'
  ctx.font = '700 15px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.textAlign = 'center'
  ctx.fillText(p.stamp, 0, 6)
  ctx.restore()

  // 人格主标题与副文案
  ctx.textAlign = 'left'
  ctx.fillStyle = '#222322'
  ctx.font = '700 30px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.fillText(p.title, 42, 118)

  ctx.fillStyle = '#696457'
  ctx.font = '400 14px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.fillText(p.tip, 42, 148)

  // 分割虚线
  ctx.strokeStyle = '#D9D2BD'
  ctx.lineWidth = 1.5
  ctx.setLineDash([6, 4])
  ctx.beginPath()
  ctx.moveTo(42, 176)
  ctx.lineTo(w - 42, 176)
  ctx.stroke()
  ctx.setLineDash([])

  // 4 项核心指标
  const metrics = [
    { label: '本月总支出', val: `¥${formatMoney(p.total)}` },
    { label: '最多支出分类', val: `${p.topCategoryName}` },
    { label: '零消费打卡', val: `${p.zeroDays} 天` },
    { label: '≤20元小额消费', val: `${p.latteCount} 笔 (≈${p.milkTeaCups}杯奶茶)` },
  ]
  metrics.forEach((m, idx) => {
    const x = 42 + idx * 162
    ctx.fillStyle = '#696457'
    ctx.font = '500 12px "PingFang SC", "Microsoft YaHei", sans-serif'
    ctx.fillText(m.label, x, 212)
    ctx.fillStyle = '#222322'
    ctx.font = '700 16px "PingFang SC", "Microsoft YaHei", sans-serif'
    ctx.fillText(m.val, x, 240)
  })

  // 底部签名
  ctx.fillStyle = '#ABA38C'
  ctx.font = '400 12px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.fillText(`生成自 CountDiary 校园智能记账 · ${store.me?.nickname ?? '同学'}`, 42, 294)

  const link = document.createElement('a')
  link.download = `CountDiary-消费人格卡-${store.month}.png`
  link.href = canvas.toDataURL('image/png')
  link.click()
  ElMessage.success('已保存消费人格手账卡')
}

async function loadLatest(): Promise<void> {
  const seq = ++requestSeq
  const targetMonth = store.month
  loading.value = true
  generating.value = false
  try {
    const [data, insightData] = await Promise.all([
      aiApi.latestDiagnosis(targetMonth),
      analyticsApi.insights(targetMonth).catch(() => null),
    ])
    if (seq !== requestSeq || targetMonth !== store.month) return
    report.value = data
    insights.value = insightData
  } catch {
    if (seq !== requestSeq || targetMonth !== store.month) return
    report.value = null
  } finally {
    if (seq === requestSeq && targetMonth === store.month) {
      loading.value = false
    }
  }
}

watch(
  () => props.active,
  (active) => {
    if (active && getToken()) void loadLatest()
  },
  { immediate: true },
)

watch(
  () => store.month,
  () => {
    requestSeq += 1
    report.value = null
    loading.value = false
    generating.value = false
    if (props.active && getToken()) void loadLatest()
  },
)

async function generate(force = true): Promise<void> {
  const seq = ++requestSeq
  const targetMonth = store.month
  generating.value = true
  try {
    const data = await aiApi.diagnose({ month: targetMonth, forceRefresh: force })
    if (seq !== requestSeq || targetMonth !== store.month) return
    report.value = data
    ElMessage.success('诊断报告已生成')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    if (seq === requestSeq && targetMonth === store.month) {
      generating.value = false
    }
  }
}
</script>

<template>
  <div class="diagnosis-panel">
    <!-- 本月消费人格手账卡（支持一键存图） -->
    <section class="persona-card">
      <div class="persona-top">
        <div class="persona-title-group">
          <span class="persona-kicker">本月消费人格 · {{ monthLabel(store.month) }}</span>
          <h3>{{ persona.title }}</h3>
          <p>{{ persona.tip }}</p>
        </div>
        <div class="persona-right">
          <span class="persona-stamp">{{ persona.stamp }}</span>
          <button type="button" class="persona-save-btn" @click="downloadPersonaCard">
            保存 PNG 卡片
          </button>
        </div>
      </div>

      <div class="persona-metrics">
        <div class="pm-item">
          <span>本月总支出</span>
          <strong>¥{{ formatMoney(persona.total) }}</strong>
        </div>
        <div class="pm-item">
          <span>最多支出分类</span>
          <strong>{{ persona.topCategoryName }}</strong>
        </div>
        <div class="pm-item">
          <span>零消费打卡</span>
          <strong>{{ persona.zeroDays }} 天</strong>
        </div>
        <div class="pm-item">
          <span>≤20元小额消费</span>
          <strong>{{ persona.latteCount }} 笔 <small>(≈{{ persona.milkTeaCups }}杯奶茶)</small></strong>
        </div>
      </div>
    </section>

    <div class="diagnosis-head">
      <p class="muted small">
        基于本月真实账单、预算执行率、零消费天数与分类排行自动生成；首次生成约需 20-60 秒，请耐心等待。
      </p>
      <el-button v-if="report" type="primary" :loading="generating" @click="generate(true)">
        重新生成
      </el-button>
    </div>

    <el-skeleton v-if="loading" :rows="8" animated />

    <template v-else-if="report">
      <article class="markdown-body" v-html="html"></article>
      <p class="muted small diagnosis-time">生成时间：{{ report.createdAt }}</p>
    </template>

    <el-empty v-else description="本月还没有诊断报告">
      <el-button type="primary" :loading="generating" @click="generate(false)">
        生成本月报告
      </el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.persona-card {
  margin-bottom: 20px;
  padding: 20px 22px;
  border-radius: 14px;
  border: 1px solid var(--line);
  background: linear-gradient(135deg, var(--surface) 0%, var(--surface-soft) 100%);
  box-shadow: var(--shadow-card);
}

.persona-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.persona-kicker {
  display: inline-block;
  padding: 2px 9px;
  border-radius: 999px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-size: 11.5px;
  font-weight: 600;
  margin-bottom: 8px;
}

.persona-title-group h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ink);
}

.persona-title-group p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}

.persona-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 10px;
}

.persona-stamp {
  padding: 4px 12px;
  border-radius: 7px;
  border: 1.5px dashed var(--brand);
  color: var(--brand);
  font-size: 12.5px;
  font-weight: 700;
  transform: rotate(-3deg);
}

.persona-save-btn {
  height: 32px;
  padding: 0 12px;
  border-radius: 8px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--ink);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: border-color 0.15s ease, background-color 0.15s ease;
}

.persona-save-btn:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.persona-metrics {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--line);
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.pm-item span {
  display: block;
  font-size: 11.5px;
  color: var(--muted);
  margin-bottom: 4px;
}

.pm-item strong {
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.pm-item small {
  font-size: 11.5px;
  font-weight: 500;
  color: var(--muted);
}

@media (max-width: 760px) {
  .persona-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi } from '@/api'
import type { DiagnosisReport } from '@/types'
import { useLedgerStore } from '@/stores/ledger'
import { monthLabel } from '@/utils/date'
import { renderMarkdown } from '@/utils/markdown'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const report = ref<DiagnosisReport | null>(null)
const loading = ref(false)
const generating = ref(false)

const html = computed(() => (report.value ? renderMarkdown(report.value.content) : ''))

async function loadLatest(): Promise<void> {
  loading.value = true
  try {
    report.value = await aiApi.latestDiagnosis(store.month)
  } catch {
    report.value = null
  } finally {
    loading.value = false
  }
}

watch(visible, (open) => {
  if (open) void loadLatest()
})

watch(
  () => store.month,
  () => {
    if (visible.value) void loadLatest()
  },
)

async function generate(force = true): Promise<void> {
  generating.value = true
  try {
    report.value = await aiApi.diagnose({ month: store.month, forceRefresh: force })
    ElMessage.success('诊断报告已生成')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    generating.value = false
  }
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="`月度消费诊断 · ${monthLabel(store.month)}`"
    width="780px"
    top="6vh"
    class="diagnosis-dialog"
  >
    <div class="diagnosis-head">
      <p class="muted small">
        基于本月真实账单、预算执行率、零消费天数与分类排行自动生成；首次生成约需 20-60 秒，请勿关闭弹窗。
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
  </el-dialog>
</template>

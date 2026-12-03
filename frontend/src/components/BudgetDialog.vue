<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useLedgerStore } from '@/stores/ledger'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const amount = ref(1500)
const saving = ref(false)

watch(visible, (open) => {
  if (!open) return
  amount.value = store.budget?.hasBudget ? store.budget.budgetAmount : 1500
})

async function save(): Promise<void> {
  if (!amount.value || amount.value <= 0) {
    ElMessage.warning('生活费额度需大于 0')
    return
  }
  saving.value = true
  try {
    await store.saveBudget(amount.value)
    ElMessage.success('本月生活费额度已更新')
    visible.value = false
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" title="设置本月生活费额度" width="min(380px, 92vw)">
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
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { toRef } from 'vue'
import { useReceiptImage } from '@/utils/receipt'

const props = defineProps<{
  receiptPath: string | null | undefined
  title?: string
}>()

const visible = defineModel<boolean>({ default: false })
const pathRef = toRef(props, 'receiptPath')
const { objectUrl, loading, error, reload } = useReceiptImage(pathRef, visible)
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="title || '消费凭证预览'"
    width="min(680px, 94vw)"
    align-center
    append-to-body
    class="receipt-lightbox-dialog"
  >
    <div v-loading="loading" class="receipt-lightbox-stage">
      <img
        v-if="objectUrl"
        :src="objectUrl"
        alt="消费凭证大图"
        class="receipt-lightbox-img"
      />
      <div v-else-if="error" class="receipt-lightbox-empty">
        <p>凭证加载失败，请检查权限或稍后重试</p>
        <el-button size="small" @click="reload">重新加载</el-button>
      </div>
      <div v-else-if="!loading" class="receipt-lightbox-empty">
        <p>暂无消费凭证</p>
      </div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.receipt-lightbox-stage {
  min-height: 240px;
  max-height: 70vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--line-soft);
  background: var(--surface-soft);
  overflow: auto;
}

.receipt-lightbox-img {
  display: block;
  max-width: 100%;
  max-height: 64vh;
  object-fit: contain;
  border-radius: 8px;
  box-shadow: 0 8px 24px -10px rgba(56, 51, 44, 0.24);
}

.receipt-lightbox-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  color: var(--muted);
  font-size: 13px;
}
</style>

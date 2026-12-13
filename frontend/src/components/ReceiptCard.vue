<script setup lang="ts">
import type { RecordItem } from '@/types'
import { formatMoney } from '@/utils/format'
import CategorySticker from '@/components/CategorySticker.vue'

withDefaults(
  defineProps<{
    record: RecordItem
    closable?: boolean
  }>(),
  {
    closable: false,
  },
)

const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <article class="receipt-card" aria-label="记账支付小票">
    <header class="rc-head">
      <div class="rc-brand">
        <span class="rc-dot" />
        <strong>COUNTDIARY · 记账小票</strong>
      </div>
      <div class="rc-head-right">
        <span class="rc-stamp">✓ 已入账</span>
        <button
          v-if="closable"
          type="button"
          class="rc-close"
          aria-label="收起小票"
          @click="emit('close')"
        >
          ×
        </button>
      </div>
    </header>

    <div class="rc-divider" />

    <dl class="rc-rows">
      <div class="rc-row">
        <dt>消费分类</dt>
        <dd>
          <CategorySticker
            :category-id="record.categoryId"
            :category-name="record.categoryName"
            :size="20"
          />
          {{ record.categoryName }}
        </dd>
      </div>
      <div class="rc-row">
        <dt>消费日期</dt>
        <dd>{{ record.recordDate }}</dd>
      </div>
      <div v-if="record.remark" class="rc-row">
        <dt>消费明细</dt>
        <dd class="rc-remark">{{ record.remark }}</dd>
      </div>
      <div v-if="record.moodTag" class="rc-row">
        <dt>消费标签</dt>
        <dd>
          <span class="rc-tag" :class="{ 'is-impulse': record.moodTag === '冲动' }">
            {{ record.moodTag }}
          </span>
        </dd>
      </div>
    </dl>

    <div class="rc-divider" />

    <div class="rc-total">
      <span>实付金额</span>
      <strong>-¥{{ formatMoney(record.amount) }}</strong>
    </div>

    <div class="rc-barcode" aria-hidden="true">
      <span class="rc-bars" />
      <span class="rc-serial">NO. {{ String(record.id).padStart(6, '0') }} · CAMPUS LEDGER</span>
    </div>
  </article>
</template>

<style scoped>
.receipt-card {
  position: relative;
  width: 100%;
  max-width: 340px;
  padding: 14px 16px 18px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  border-bottom: none;
  border-radius: 12px 12px 0 0;
  box-shadow: 0 8px 24px rgba(56, 51, 44, 0.09);
  font-variant-numeric: tabular-nums;
  animation: receipt-print 0.34s cubic-bezier(0.22, 1, 0.36, 1) both;
}

/* 底部小票锯齿边缘 */
.receipt-card::after {
  content: '';
  position: absolute;
  left: -1px;
  right: -1px;
  bottom: -7px;
  height: 8px;
  background-image:
    linear-gradient(135deg, var(--surface-soft) 50%, transparent 50%),
    linear-gradient(225deg, var(--surface-soft) 50%, transparent 50%);
  background-position: 0 0, 0 0;
  background-size: 12px 8px;
  background-repeat: repeat-x;
  filter: drop-shadow(0 2px 1px rgba(56, 51, 44, 0.08));
}

@keyframes receipt-print {
  from {
    opacity: 0;
    transform: translateY(-8px) scale(0.98);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.rc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.rc-brand {
  display: flex;
  align-items: center;
  gap: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  letter-spacing: 0.04em;
  color: var(--muted);
}

.rc-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--butter);
  border: 1px solid var(--ink);
}

.rc-head-right {
  display: flex;
  align-items: center;
  gap: 6px;
}

.rc-stamp {
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--success-soft);
  border: 1px solid var(--brand-line);
  color: var(--success);
  font-size: 10.5px;
  font-weight: 600;
}

.rc-close {
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--muted-soft);
  font-size: 15px;
  line-height: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.rc-close:hover {
  background: var(--canvas);
  color: var(--ink);
}

.rc-divider {
  margin: 10px 0;
  border-top: 1px dashed var(--line);
}

.rc-rows {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rc-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  font-size: 12px;
}

.rc-row dt {
  color: var(--muted);
  flex-shrink: 0;
}

.rc-row dd {
  margin: 0;
  color: var(--ink);
  font-weight: 500;
  text-align: right;
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.rc-cat-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.rc-remark {
  max-width: 190px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rc-tag {
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--butter-soft);
  color: var(--ink);
  font-size: 11px;
  font-weight: 600;
}

.rc-tag.is-impulse {
  background: var(--danger-soft);
  color: var(--danger);
}

.rc-total {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.rc-total span {
  font-size: 12px;
  font-weight: 600;
  color: var(--muted);
}

.rc-total strong {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 18px;
  font-weight: 700;
  color: var(--danger);
}

.rc-barcode {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.rc-bars {
  width: 100%;
  height: 14px;
  opacity: 0.35;
  background-image: repeating-linear-gradient(
    90deg,
    var(--ink) 0px,
    var(--ink) 2px,
    transparent 2px,
    transparent 4px,
    var(--ink) 4px,
    var(--ink) 5px,
    transparent 5px,
    transparent 8px,
    var(--ink) 8px,
    var(--ink) 11px,
    transparent 11px,
    transparent 13px
  );
}

.rc-serial {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 9.5px;
  letter-spacing: 0.08em;
  color: var(--muted-soft);
}
</style>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    categoryId?: number | null
    categoryName?: string
    icon?: string
    size?: number
  }>(),
  {
    size: 26,
  },
)

type GlyphKey =
  | 'food'
  | 'drink'
  | 'bus'
  | 'book'
  | 'daily'
  | 'game'
  | 'cloth'
  | 'health'
  | 'social'
  | 'other-exp'
  | 'allowance'
  | 'award'
  | 'other-inc'

const NAME_TO_KEY: Record<string, GlyphKey> = {
  餐饮美食: 'food',
  零食饮料: 'drink',
  零食饮品: 'drink',
  交通出行: 'bus',
  学习资料: 'book',
  学习教材: 'book',
  生活日用: 'daily',
  休闲娱乐: 'game',
  数码娱乐: 'game',
  服饰美妆: 'cloth',
  医疗健康: 'health',
  人情社交: 'social',
  社交聚会: 'social',
  其他支出: 'other-exp',
  生活费: 'allowance',
  兼职奖学金: 'award',
  其他收入: 'other-inc',
}

const ID_TO_KEY: Record<number, GlyphKey> = {
  1: 'food',
  2: 'drink',
  3: 'bus',
  4: 'book',
  5: 'daily',
  6: 'game',
  7: 'cloth',
  8: 'health',
  9: 'social',
  10: 'other-exp',
  11: 'allowance',
  12: 'award',
  13: 'other-inc',
}

const ICON_TO_KEY: Record<string, GlyphKey> = {
  Utensils: 'food',
  Coffee: 'drink',
  Bus: 'bus',
  BookOpen: 'book',
  ShoppingBag: 'daily',
  Gamepad2: 'game',
  Shirt: 'cloth',
  HeartPulse: 'health',
  Users: 'social',
  MoreHorizontal: 'other-exp',
  Wallet: 'allowance',
  Award: 'award',
  PlusCircle: 'other-inc',
}

const SPOT_COLORS: Record<GlyphKey, string> = {
  food: '#f4c7b2',
  drink: '#f8e098',
  bus: '#bdd6ea',
  book: '#c4d3e4',
  daily: '#bce0d2',
  game: '#d5c7e4',
  cloth: '#e8c3cf',
  health: '#ecc1bc',
  social: '#f5da9a',
  'other-exp': '#d9d2bd',
  allowance: '#bdd6ea',
  award: '#f8e098',
  'other-inc': '#bce0d2',
}

const glyphKey = computed<GlyphKey>(() => {
  if (props.categoryName && NAME_TO_KEY[props.categoryName]) {
    return NAME_TO_KEY[props.categoryName]!
  }
  if (props.icon && ICON_TO_KEY[props.icon]) {
    return ICON_TO_KEY[props.icon]!
  }
  if (typeof props.categoryId === 'number' && ID_TO_KEY[props.categoryId]) {
    return ID_TO_KEY[props.categoryId]!
  }
  return 'other-exp'
})

const spotColor = computed(() => SPOT_COLORS[glyphKey.value])
const svgSize = computed(() => Math.max(14, props.size - 8))
</script>

<template>
  <span
    class="cat-sticker"
    :style="{ width: `${size}px`, height: `${size}px` }"
    aria-hidden="true"
  >
    <svg
      viewBox="0 0 24 24"
      class="cat-sticker-svg"
      :style="{ width: `${svgSize}px`, height: `${svgSize}px` }"
    >
      <!-- 1. 餐饮美食：热气拉面碗 + 筷子 -->
      <template v-if="glyphKey === 'food'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M5 12h14a7 7 0 0 1-14 0Z" />
        </g>
        <g class="cat-stroke">
          <path d="M4.5 11.5h15a7.5 7.5 0 0 1-15 0Z" />
          <path d="M9 19h6" />
          <path d="M8.5 7.5c0-1.2 1-1.5 1-2.5M12.5 7c0-1.2 1-1.5 1-2.5M15.5 11.5l3.5-5" />
        </g>
      </template>

      <!-- 2. 零食饮料：吸管奶茶/拿铁杯 -->
      <template v-else-if="glyphKey === 'drink'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M7.5 9.5h9l-1.1 9.5a2 2 0 0 1-2 1.8h-2.8a2 2 0 0 1-2-1.8L7.5 9.5Z" />
        </g>
        <g class="cat-stroke">
          <path d="M6.5 9h11M7.5 9l1 10a2 2 0 0 0 2 1.8h3a2 2 0 0 0 2-1.8l1-10" />
          <path d="M12 9V4.5l2.5-1" />
          <path d="M9 14h6" />
        </g>
      </template>

      <!-- 3. 交通出行：圆润校园小巴 -->
      <template v-else-if="glyphKey === 'bus'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <rect x="5" y="5" width="14" height="12" rx="3" />
        </g>
        <g class="cat-stroke">
          <rect x="5" y="5" width="14" height="12" rx="3" />
          <path d="M5 11.5h14" />
          <circle cx="8.5" cy="14.5" r="1" />
          <circle cx="15.5" cy="14.5" r="1" />
          <path d="M7 17v2M17 17v2" />
        </g>
      </template>

      <!-- 4. 学习资料：翻开精装书 -->
      <template v-else-if="glyphKey === 'book'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M4.5 6.5c2.5-.8 5.2-.5 7.5 1 2.3-1.5 5-1.8 7.5-1v11.5c-2.5-.8-5.2-.5-7.5 1-2.3-1.5-5-1.8-7.5-1V6.5Z" />
        </g>
        <g class="cat-stroke">
          <path d="M4.5 6.5c2.5-.8 5.2-.5 7.5 1 2.3-1.5 5-1.8 7.5-1v11.5c-2.5-.8-5.2-.5-7.5 1-2.3-1.5-5-1.8-7.5-1V6.5Z" />
          <path d="M12 7.5V19" />
        </g>
      </template>

      <!-- 5. 生活日用：帆布购物袋 -->
      <template v-else-if="glyphKey === 'daily'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M6 8.5h12l-1 11a2 2 0 0 1-2 1.8H9a2 2 0 0 1-2-1.8l-1-11Z" />
        </g>
        <g class="cat-stroke">
          <path d="M6 8.5h12l-1 11a2 2 0 0 1-2 1.8H9a2 2 0 0 1-2-1.8l-1-11Z" />
          <path d="M9 8.5V6.5a3 3 0 0 1 6 0v2" />
        </g>
      </template>

      <!-- 6. 休闲娱乐：圆润游戏手柄 -->
      <template v-else-if="glyphKey === 'game'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M7 8.5h10a4 4 0 0 1 3.5 5.6l-1 2.4a2.2 2.2 0 0 1-3.8.5L14 15h-4l-1.7 2a2.2 2.2 0 0 1-3.8-.5l-1-2.4A4 4 0 0 1 7 8.5Z" />
        </g>
        <g class="cat-stroke">
          <path d="M7 8.5h10a4 4 0 0 1 3.5 5.6l-1 2.4a2.2 2.2 0 0 1-3.8.5L14 15h-4l-1.7 2a2.2 2.2 0 0 1-3.8-.5l-1-2.4A4 4 0 0 1 7 8.5Z" />
          <path d="M8.5 11v2.5M7.25 12.25h2.5" />
          <circle cx="15.5" cy="11.5" r="0.8" />
          <circle cx="17" cy="13" r="0.8" />
        </g>
      </template>

      <!-- 7. 服饰美妆：T 恤衫 -->
      <template v-else-if="glyphKey === 'cloth'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M8.5 4.5 4 7.5l2.2 3.2 2.3-1.4V19.5h7V9.3l2.3 1.4L20 7.5l-4.5-3-1.8 1.8h-3.4L8.5 4.5Z" />
        </g>
        <g class="cat-stroke">
          <path d="M8.5 4.5 4 7.5l2.2 3.2 2.3-1.4V19.5h7V9.3l2.3 1.4L20 7.5l-4.5-3a2.5 2.5 0 0 1-7 0Z" />
        </g>
      </template>

      <!-- 8. 医疗健康：暖心十字 -->
      <template v-else-if="glyphKey === 'health'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <path d="M12 19.5s-7-4.4-7-9.6A4.2 4.2 0 0 1 12 7a4.2 4.2 0 0 1 7 2.9c0 5.2-7 9.6-7 9.6Z" />
        </g>
        <g class="cat-stroke">
          <path d="M12 19.5s-7-4.4-7-9.6A4.2 4.2 0 0 1 12 7a4.2 4.2 0 0 1 7 2.9c0 5.2-7 9.6-7 9.6Z" />
          <path d="M9.5 11.8h5M12 9.3v5" />
        </g>
      </template>

      <!-- 9. 人情社交：蝴蝶结礼盒 -->
      <template v-else-if="glyphKey === 'social'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <rect x="4.5" y="10" width="15" height="9.5" rx="2" />
        </g>
        <g class="cat-stroke">
          <rect x="4.5" y="10" width="15" height="9.5" rx="2" />
          <path d="M3.5 10h17V7.5a1.5 1.5 0 0 0-1.5-1.5H5A1.5 1.5 0 0 0 3.5 7.5V10Z" />
          <path d="M12 6v13.5" />
          <path d="M12 6c-1.2-2.2-4-2.2-4-.3 0 1.4 2.5 1.5 4 .3 1.5 1.2 4 1.1 4-.3 0-1.9-2.8-1.9-4 .3Z" />
        </g>
      </template>

      <!-- 11. 生活费：小钱包 -->
      <template v-else-if="glyphKey === 'allowance'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <rect x="4" y="7" width="16" height="12" rx="3" />
        </g>
        <g class="cat-stroke">
          <rect x="4" y="7" width="16" height="12" rx="3" />
          <path d="M14.5 11.5h5.5v3h-5.5a1.5 1.5 0 0 1 0-3Z" />
          <path d="M6.5 7V5.5A1.5 1.5 0 0 1 8 4h8" />
        </g>
      </template>

      <!-- 12. 兼职奖学金：勋章 -->
      <template v-else-if="glyphKey === 'award'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <circle cx="12" cy="9.5" r="5" />
        </g>
        <g class="cat-stroke">
          <circle cx="12" cy="9.5" r="5" />
          <path d="m9 14-1.5 6 4.5-2.2L16.5 20 15 14" />
          <path d="M12 7v5M9.5 9.5h5" />
        </g>
      </template>

      <!-- 13. 其他收入：闪亮金币 -->
      <template v-else-if="glyphKey === 'other-inc'">
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <circle cx="12" cy="12" r="7.5" />
        </g>
        <g class="cat-stroke">
          <circle cx="12" cy="12" r="7.5" />
          <path d="M9.5 9.5 12 12.2l2.5-2.7M9.5 13h5M9.5 15.2h5M12 12.2V17" />
        </g>
      </template>

      <!-- 10. 其他支出：收纳小方盒 -->
      <template v-else>
        <g :fill="spotColor" transform="translate(1.8, 1.5)">
          <rect x="5" y="5" width="14" height="14" rx="4" />
        </g>
        <g class="cat-stroke">
          <rect x="5" y="5" width="14" height="14" rx="4" />
          <circle cx="9" cy="12" r="1" />
          <circle cx="12" cy="12" r="1" />
          <circle cx="15" cy="12" r="1" />
        </g>
      </template>
    </svg>
  </span>
</template>

<style scoped>
.cat-sticker {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  border-radius: 8px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
}

.cat-sticker-svg {
  overflow: visible;
  display: block;
}

.cat-stroke {
  fill: none;
  stroke: var(--ink);
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>

<script lang="ts">
import { ref as moduleRef } from 'vue'

const sharedMiddleCrying = moduleRef(false)
const sharedRightAngry = moduleRef(false)
</script>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, useId, watch } from 'vue'

export type MascotMode = 'tracking' | 'hiding' | 'peeking'
export type MascotMood = 'idle' | 'error' | 'success'

const props = withDefaults(
  defineProps<{
    mode?: MascotMode
    mood?: MascotMood
    eyeOnly?: boolean
  }>(),
  {
    mode: 'tracking',
    mood: 'idle',
    eyeOnly: false,
  },
)

const uid = useId()
const effectiveMode = computed<MascotMode>(() => (props.eyeOnly ? 'tracking' : props.mode))
const effectiveMood = computed<MascotMood>(() => (props.eyeOnly ? 'idle' : props.mood))

interface EyeOffset {
  x: number
  y: number
}

interface PetHeart {
  id: number
  offsetX: number
  offsetY: number
  scale: number
  delayMs: number
  swayX: number
  fill: string
}

interface PetEffect {
  id: number
  leftPct: number
  topPct: number
  danmakuDriftX: number
  hearts: PetHeart[]
}

const EYE_MAX_OFFSETS = [3.8, 3.8, 4.2, 4.2, 4.0, 4.0] as const
const FISH_ANCHORS = [
  { leftPct: 19.5, topPct: 16 },
  { leftPct: 50, topPct: 9 },
  { leftPct: 81, topPct: 16 },
] as const

const eyeSocketRefs = ref<Array<SVGCircleElement | null>>([])
const pupilOffsets = reactive<EyeOffset[]>(
  Array.from({ length: 6 }, () => ({ x: 0, y: 0 })),
)
const blinking = reactive<boolean[]>([false, false, false])
const petted = reactive<boolean[]>([false, false, false])
const petEffects = ref<PetEffect[]>([])
const isSlapping = ref(false)
const isMiddleCrying = sharedMiddleCrying
const isRightAngry = sharedRightAngry
const isMiddleBehaving = ref(false)
const showBonkStar = ref(false)

let rafId: number | null = null
let latestPointer: { x: number; y: number } | null = null
let nextPetEffectId = 1
const blinkTimers: number[] = []
const prankTimers: number[] = []
const petTimers: number[] = []
const petBounceTimers: Array<number | null> = [null, null, null]

function setEyeSocketRef(index: number, el: unknown): void {
  eyeSocketRefs.value[index] = el instanceof SVGCircleElement ? el : null
}

function resetPupils(): void {
  for (const offset of pupilOffsets) {
    offset.x = 0
    offset.y = 0
  }
}

function updatePupils(): void {
  rafId = null
  if (!latestPointer || effectiveMode.value === 'hiding') return

  const { x: mx, y: my } = latestPointer
  for (let i = 0; i < 6; i++) {
    if ((i === 2 || i === 3) && isMiddleCrying.value) {
      const target = pupilOffsets[i]
      if (target) {
        target.x = 3.8
        target.y = -0.8
      }
      continue
    }
    const el = eyeSocketRefs.value[i]
    if (!el) continue
    const rect = el.getBoundingClientRect()
    if (rect.width === 0 || rect.height === 0) continue

    const cx = rect.left + rect.width / 2
    const cy = rect.top + rect.height / 2
    const dx = mx - cx
    const dy = my - cy
    const angle = Math.atan2(dy, dx)
    const maxOffset = EYE_MAX_OFFSETS[i] ?? 4.0
    const dist = Math.min(maxOffset, Math.hypot(dx, dy) / 28)

    const target = pupilOffsets[i]
    if (target) {
      target.x = Number((Math.cos(angle) * dist).toFixed(2))
      target.y = Number((Math.sin(angle) * dist).toFixed(2))
    }
  }
}

function handlePointerMove(event: PointerEvent): void {
  latestPointer = { x: event.clientX, y: event.clientY }
  if (effectiveMode.value === 'hiding') return
  if (rafId === null) {
    rafId = window.requestAnimationFrame(updatePupils)
  }
}

function scheduleBlink(fishIndex: number): void {
  const delay = 2800 + Math.random() * 3400
  const timer = window.setTimeout(() => {
    if (effectiveMode.value !== 'hiding') {
      blinking[fishIndex] = true
      const openTimer = window.setTimeout(() => {
        blinking[fishIndex] = false
        scheduleBlink(fishIndex)
      }, 140)
      blinkTimers.push(openTimer)
    } else {
      scheduleBlink(fishIndex)
    }
  }, delay)
  blinkTimers.push(timer)
}

function triggerPeekSlap(): void {
  if (props.eyeOnly || isMiddleCrying.value || isSlapping.value) return

  const slapStart = window.setTimeout(() => {
    if (effectiveMode.value !== 'peeking') return
    isSlapping.value = true

    const impactTimer = window.setTimeout(() => {
      showBonkStar.value = true
      isMiddleCrying.value = true
      isRightAngry.value = true
      if (pupilOffsets[2]) {
        pupilOffsets[2].x = 3.8
        pupilOffsets[2].y = -0.8
      }
      if (pupilOffsets[3]) {
        pupilOffsets[3].x = 3.8
        pupilOffsets[3].y = -0.8
      }
    }, 160)

    const endTimer = window.setTimeout(() => {
      isSlapping.value = false
      showBonkStar.value = false
    }, 520)

    prankTimers.push(impactTimer, endTimer)
  }, 320)

  prankTimers.push(slapStart)
}
function triggerPetBounce(fishIndex: 0 | 1 | 2): void {
  const existing = petBounceTimers[fishIndex]
  if (existing !== null) {
    window.clearTimeout(existing)
    petBounceTimers[fishIndex] = null
  }
  petted[fishIndex] = false
  window.requestAnimationFrame(() => {
    petted[fishIndex] = true
    petBounceTimers[fishIndex] = window.setTimeout(() => {
      petted[fishIndex] = false
      petBounceTimers[fishIndex] = null
    }, 380)
  })
}

function spawnPetEffect(fishIndex: 0 | 1 | 2): void {
  const anchor = FISH_ANCHORS[fishIndex]
  const id = nextPetEffectId++
  const driftX = Math.round((Math.random() - 0.5) * 26)
  const effect: PetEffect = {
    id,
    leftPct: anchor.leftPct,
    topPct: anchor.topPct,
    danmakuDriftX: driftX,
    hearts: [
      {
        id: 1,
        offsetX: -14 + Math.round((Math.random() - 0.5) * 6),
        offsetY: 6,
        scale: 0.78,
        delayMs: 40,
        swayX: -8,
        fill: '#fda4af',
      },
      {
        id: 2,
        offsetX: Math.round((Math.random() - 0.5) * 8),
        offsetY: 0,
        scale: 1.05,
        delayMs: 0,
        swayX: 4,
        fill: '#fb7185',
      },
      {
        id: 3,
        offsetX: 15 + Math.round((Math.random() - 0.5) * 6),
        offsetY: 8,
        scale: 0.72,
        delayMs: 90,
        swayX: 9,
        fill: '#f43f5e',
      },
    ],
  }

  petEffects.value.push(effect)
  const cleanupTimer = window.setTimeout(() => {
    petEffects.value = petEffects.value.filter((item) => item.id !== id)
  }, 1300)
  petTimers.push(cleanupTimer)
}

function handleFishPet(fishIndex: 0 | 1 | 2): void {
  if (props.eyeOnly) return

  if (fishIndex === 1 && isMiddleCrying.value) {
    isMiddleCrying.value = false
    if (effectiveMode.value === 'peeking') {
      isMiddleBehaving.value = true
    }
    if (effectiveMode.value !== 'hiding' && latestPointer) {
      updatePupils()
    } else {
      if (pupilOffsets[2]) {
        pupilOffsets[2].x = 0
        pupilOffsets[2].y = 0
      }
      if (pupilOffsets[3]) {
        pupilOffsets[3].x = 0
        pupilOffsets[3].y = 0
      }
    }
  }

  if (fishIndex === 2 && isRightAngry.value) {
    isRightAngry.value = false
  }

  triggerPetBounce(fishIndex)
  spawnPetEffect(fishIndex)
}

watch(
  effectiveMode,
  (nextMode) => {
    if (nextMode === 'hiding') {
      resetPupils()
    } else if (latestPointer) {
      updatePupils()
    }

    if (nextMode === 'peeking') {
      triggerPeekSlap()
    } else {
      isMiddleBehaving.value = false
    }
  },
)

onMounted(() => {
  if (isMiddleCrying.value) {
    if (pupilOffsets[2]) {
      pupilOffsets[2].x = 3.8
      pupilOffsets[2].y = -0.8
    }
    if (pupilOffsets[3]) {
      pupilOffsets[3].x = 3.8
      pupilOffsets[3].y = -0.8
    }
  }
  const reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  if (!reducedMotion) {
    window.addEventListener('pointermove', handlePointerMove, { passive: true })
    scheduleBlink(0)
    scheduleBlink(1)
    scheduleBlink(2)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('pointermove', handlePointerMove)
  if (rafId !== null) {
    window.cancelAnimationFrame(rafId)
  }
  for (const timer of blinkTimers) {
    window.clearTimeout(timer)
  }
  for (const timer of prankTimers) {
    window.clearTimeout(timer)
  }
  for (const timer of petTimers) {
    window.clearTimeout(timer)
  }
  for (const timer of petBounceTimers) {
    if (timer !== null) {
      window.clearTimeout(timer)
    }
  }
})
</script>

<template>
  <div
    class="login-mascots"
    :class="[
      `is-${effectiveMode}`,
      `mood-${effectiveMood}`,
      {
        'is-interactive': !eyeOnly,
        'is-slapping': isSlapping,
        'is-middle-crying': isMiddleCrying,
        'is-right-angry': isRightAngry,
        'is-middle-behaving': isMiddleBehaving,
      },
    ]"
    aria-hidden="true"
  >
    <div v-if="!eyeOnly" class="pet-effects-layer" aria-hidden="true">
      <div
        v-for="effect in petEffects"
        :key="effect.id"
        class="pet-effect-anchor"
        :style="{ left: `${effect.leftPct}%`, top: `${effect.topPct}%` }"
      >
        <div
          class="pet-danmaku"
          :style="{ '--drift-x': `${effect.danmakuDriftX}px` }"
        >
          <svg class="pet-danmaku-heart" viewBox="0 0 24 24" aria-hidden="true">
            <path
              d="M12 20.6C11.7 20.6 11.4 20.5 11.1 20.3C6.1 16.2 3 13 3 8.9C3 5.9 5.3 3.6 8.2 3.6C9.9 3.6 11.3 4.4 12 5.7C12.7 4.4 14.1 3.6 15.8 3.6C18.7 3.6 21 5.9 21 8.9C21 13 17.9 16.2 12.9 20.3C12.6 20.5 12.3 20.6 12 20.6Z"
              fill="#fb7185"
              stroke="#1e293b"
              stroke-width="1.8"
              stroke-linejoin="round"
            />
          </svg>
          <span>好感+1</span>
        </div>

        <svg
          v-for="heart in effect.hearts"
          :key="heart.id"
          class="pet-heart"
          viewBox="0 0 24 24"
          :style="{
            '--hx': `${heart.offsetX}px`,
            '--hy': `${heart.offsetY}px`,
            '--hscale': heart.scale,
            '--hsway': `${heart.swayX}px`,
            animationDelay: `${heart.delayMs}ms`,
          }"
          aria-hidden="true"
        >
          <path
            d="M12 20.6C11.7 20.6 11.4 20.5 11.1 20.3C6.1 16.2 3 13 3 8.9C3 5.9 5.3 3.6 8.2 3.6C9.9 3.6 11.3 4.4 12 5.7C12.7 4.4 14.1 3.6 15.8 3.6C18.7 3.6 21 5.9 21 8.9C21 13 17.9 16.2 12.9 20.3C12.6 20.5 12.3 20.6 12 20.6Z"
            :fill="heart.fill"
            stroke="#1e293b"
            stroke-width="1.8"
            stroke-linejoin="round"
          />
        </svg>
      </div>
    </div>

    <svg
      class="mascots-svg"
      viewBox="0 0 360 142"
      xmlns="http://www.w3.org/2000/svg"
    >
      <defs>
        <!-- 半睁眼睑裁切，确保瞳孔不超出眼眶 -->
        <clipPath :id="`${uid}-left-1`">
          <circle cx="58" cy="56" r="10" />
        </clipPath>
        <clipPath :id="`${uid}-left-2`">
          <circle cx="78" cy="56" r="10" />
        </clipPath>
        <clipPath :id="`${uid}-center-1`">
          <circle cx="169" cy="50" r="10.5" />
        </clipPath>
        <clipPath :id="`${uid}-center-2`">
          <circle cx="191" cy="50" r="10.5" />
        </clipPath>
        <clipPath :id="`${uid}-right-1`">
          <circle cx="281" cy="58" r="10" />
        </clipPath>
        <clipPath :id="`${uid}-right-2`">
          <circle cx="303" cy="58" r="10" />
        </clipPath>
      </defs>

      <!-- 气泡装饰 -->
      <g class="bubbles">
        <circle cx="20" cy="34" r="4.5" />
        <circle cx="13" cy="20" r="2.4" />
        <circle cx="342" cy="30" r="4" />
        <circle cx="350" cy="18" r="2.2" />
      </g>

      <!-- ========== 1. 左侧：浅蓝白T比奇堡路人鱼 ========== -->
      <g
        class="fish fish-left"
        :class="{ 'is-petted': petted[0] }"
        @pointerdown.prevent
        @click="handleFishPet(0)"
      >
        <!-- 头顶小绿鳍 -->
        <path
          d="M 66 28 C 63 14, 72 11, 76 16 C 80 12, 85 18, 80 28 Z"
          fill="#86efac"
          stroke="#1e293b"
          stroke-width="2.2"
          stroke-linejoin="round"
        />
        <!-- 背后蓝色背鳍 -->
        <path
          d="M 98 62 C 110 64, 113 84, 108 106 L 97 104 Z"
          fill="#38bdf8"
          stroke="#1e293b"
          stroke-width="2.2"
          stroke-linejoin="round"
        />
        <!-- 头部与身体 -->
        <path
          d="M 42 108 C 42 54, 48 26, 70 26 C 92 26, 100 54, 100 108 Z"
          fill="#d4f3fc"
          stroke="#1e293b"
          stroke-width="2.5"
          stroke-linejoin="round"
        />
        <!-- 侧脸粉红斑点 -->
        <circle cx="88" cy="68" r="2.4" fill="#f472b6" />
        <circle cx="94" cy="76" r="2" fill="#f472b6" />
        <circle cx="86" cy="82" r="1.8" fill="#f472b6" />

        <!-- 白色T恤 -->
        <path
          d="M 33 142 L 36 112 C 38 103, 50 100, 70 100 C 90 100, 102 103, 104 112 L 107 142 Z"
          fill="#ffffff"
          stroke="#1e293b"
          stroke-width="2.5"
          stroke-linejoin="round"
        />

        <!-- 眼睛（半睁死鱼眼） -->
        <g class="eyes-group" :class="{ 'is-blinking': blinking[0] }">
          <circle
            :ref="(el) => setEyeSocketRef(0, el)"
            cx="58"
            cy="56"
            r="10"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-left-1)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[0]?.x ?? 0}px, ${pupilOffsets[0]?.y ?? 0}px)` }"
            >
              <circle cx="58" cy="59" r="3.6" fill="#1e293b" />
            </g>
            <!-- 上眼睑 -->
            <path d="M 46 44 H 70 V 55 H 46 Z" fill="#d4f3fc" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="58" cy="56" r="10" fill="none" stroke="#1e293b" stroke-width="2.3" />

          <circle
            :ref="(el) => setEyeSocketRef(1, el)"
            cx="78"
            cy="56"
            r="10"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-left-2)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[1]?.x ?? 0}px, ${pupilOffsets[1]?.y ?? 0}px)` }"
            >
              <circle cx="78" cy="59" r="3.6" fill="#1e293b" />
            </g>
            <!-- 上眼睑 -->
            <path d="M 66 44 H 90 V 55 H 66 Z" fill="#d4f3fc" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="78" cy="56" r="10" fill="none" stroke="#1e293b" stroke-width="2.3" />
        </g>

        <!-- 厚嘴唇 -->
        <path
          d="M 48 80 C 48 74, 72 74, 78 79 C 81 82, 77 87, 63 87 C 50 87, 48 84, 48 80 Z"
          fill="#f6d6d2"
          stroke="#1e293b"
          stroke-width="2.1"
        />
        <path d="M 50 81 Q 63 80 76 81" fill="none" stroke="#1e293b" stroke-width="1.8" stroke-linecap="round" />

        <!-- 手（条纹浅蓝鱼鳍手） -->
        <g class="fin fin-left-1">
          <ellipse cx="0" cy="0" rx="13" ry="10" fill="#d4f3fc" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -5 -7 V 7 M 0 -9 V 9 M 5 -7 V 7" stroke="#67c8e8" stroke-width="1.8" stroke-linecap="round" />
        </g>
        <g class="fin fin-left-2">
          <ellipse cx="0" cy="0" rx="13" ry="10" fill="#d4f3fc" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -5 -7 V 7 M 0 -9 V 9 M 5 -7 V 7" stroke="#67c8e8" stroke-width="1.8" stroke-linecap="round" />
        </g>
      </g>

      <!-- ========== 2. 中间：柠檬黄高个子路人鱼 ========== -->
      <g
        class="fish fish-center"
        :class="{ 'is-petted': petted[1] }"
        @pointerdown.prevent
        @click="handleFishPet(1)"
      >
        <!-- 紫灰色背鳍 -->
        <path
          d="M 192 20 C 209 22, 217 44, 214 96 L 204 96 Z"
          fill="#7e7c9f"
          stroke="#1e293b"
          stroke-width="2.4"
          stroke-linejoin="round"
        />
        <!-- 黄色长条身体 -->
        <path
          d="M 150 142 L 150 56 C 150 26, 163 16, 180 16 C 197 16, 209 26, 209 56 L 209 142 Z"
          fill="#f3ef7a"
          stroke="#1e293b"
          stroke-width="2.6"
          stroke-linejoin="round"
        />
        <!-- 底部浅蓝裤腰 -->
        <path
          d="M 148 142 L 149 124 C 165 121, 195 121, 211 124 L 212 142 Z"
          fill="#d2eef9"
          stroke="#1e293b"
          stroke-width="2.4"
          stroke-linejoin="round"
        />

        <!-- 被打后的视觉细节：小鼓包 + 创可贴 + 脸颊红印 + 委屈乌云 -->
        <g v-if="isMiddleCrying" class="hurt-marks">
          <!-- 头顶小鼓包 -->
          <path
            d="M 188 18 C 191 8, 203 10, 201 22"
            fill="#fda4af"
            stroke="#1e293b"
            stroke-width="2"
            stroke-linecap="round"
          />
          <!-- 白色斜贴创可贴 -->
          <g transform="translate(194, 28) rotate(24)">
            <rect x="-8" y="-3.5" width="16" height="7" rx="2" fill="#fffaf3" stroke="#1e293b" stroke-width="1.6" />
            <line x1="-2.5" y1="-3.2" x2="-2.5" y2="3.2" stroke="#cbd5e1" stroke-width="1.2" />
            <line x1="2.5" y1="-3.2" x2="2.5" y2="3.2" stroke="#cbd5e1" stroke-width="1.2" />
          </g>
          <!-- 右脸颊巴掌红晕 -->
          <ellipse cx="201" cy="68" rx="6" ry="3.8" fill="#fb7185" opacity="0.52" />
          <!-- 头顶委屈小乌云 -->
          <g class="sad-cloud" transform="translate(154, 4)">
            <path
              d="M 4 12 C 1 12, 0 9, 2 7 C 2 3, 7 1, 11 4 C 14 2, 19 4, 19 8 C 21 9, 20 12, 17 12 Z"
              fill="#94a3b8"
              stroke="#1e293b"
              stroke-width="1.6"
              stroke-linejoin="round"
            />
          </g>
        </g>

        <!-- 眼睛（半睁死鱼眼 + 眼袋） -->
        <g class="eyes-group" :class="{ 'is-blinking': blinking[1] }">
          <circle
            :ref="(el) => setEyeSocketRef(2, el)"
            cx="169"
            cy="50"
            r="10.5"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-center-1)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[2]?.x ?? 0}px, ${pupilOffsets[2]?.y ?? 0}px)` }"
            >
              <circle cx="169" cy="53" r="3.8" fill="#1e293b" />
            </g>
            <path d="M 156 38 H 182 V 49 H 156 Z" fill="#f3ef7a" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="169" cy="50" r="10.5" fill="none" stroke="#1e293b" stroke-width="2.3" />

          <circle
            :ref="(el) => setEyeSocketRef(3, el)"
            cx="191"
            cy="50"
            r="10.5"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-center-2)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[3]?.x ?? 0}px, ${pupilOffsets[3]?.y ?? 0}px)` }"
            >
              <circle cx="191" cy="53" r="3.8" fill="#1e293b" />
            </g>
            <path d="M 178 38 H 204 V 49 H 178 Z" fill="#f3ef7a" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="191" cy="50" r="10.5" fill="none" stroke="#1e293b" stroke-width="2.3" />

          <!-- 眼袋细线 -->
          <path d="M 162 64 Q 169 66 175 64 M 185 64 Q 191 66 198 64" fill="none" stroke="#1e293b" stroke-width="1.4" stroke-linecap="round" />

          <!-- 水汪汪眼眶高光（不遮眼时可见） -->
          <g v-if="isMiddleCrying">
            <ellipse cx="166" cy="57" rx="3.2" ry="1.8" fill="#7dd3fc" opacity="0.85" />
            <ellipse cx="188" cy="57" rx="3.2" ry="1.8" fill="#7dd3fc" opacity="0.85" />
          </g>
        </g>

        <!-- 委屈巴巴哭泣嘴 vs 平时扁平厚嘴唇 -->
        <template v-if="isMiddleCrying">
          <path
            d="M 163 82 Q 179 71 196 82"
            fill="none"
            stroke="#1e293b"
            stroke-width="2.6"
            stroke-linecap="round"
          />
          <path
            d="M 167 84 Q 179 77 192 84"
            fill="#f2e6dc"
            stroke="#1e293b"
            stroke-width="1.8"
            stroke-linecap="round"
          />
        </template>
        <template v-else>
          <path
            d="M 157 76 C 157 70, 198 71, 200 76 C 201 81, 194 83, 178 83 C 162 83, 157 81, 157 76 Z"
            fill="#f2e6dc"
            stroke="#1e293b"
            stroke-width="2.2"
          />
          <path d="M 159 77 H 197" stroke="#1e293b" stroke-width="1.8" stroke-linecap="round" />
        </template>

        <!-- 手（黄色小手） -->
        <g class="fin fin-center-1">
          <ellipse cx="0" cy="0" rx="13" ry="10.5" fill="#f3ef7a" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -4 -3 L 3 -3 M -4 3 L 3 3" stroke="#1e293b" stroke-width="1.5" stroke-linecap="round" />
        </g>
        <g class="fin fin-center-2">
          <ellipse cx="0" cy="0" rx="13" ry="10.5" fill="#f3ef7a" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -3 -3 L 4 -3 M -3 3 L 4 3" stroke="#1e293b" stroke-width="1.5" stroke-linecap="round" />
        </g>

        <!-- 流眼泪 + 小鼻涕泡（放在手部之后，捂眼时也能看到，直到刷新或摸头安慰） -->
        <g v-if="isMiddleCrying" class="tears">
          <path d="M 164 60 Q 161 76 163 95" fill="none" stroke="#38bdf8" stroke-width="3.2" stroke-linecap="round" opacity="0.9" />
          <path d="M 196 60 Q 199 76 197 95" fill="none" stroke="#38bdf8" stroke-width="3.2" stroke-linecap="round" opacity="0.9" />
          <path class="tear-drop tear-drop-1" d="M 163 68 C 160 74, 160 78, 163 78 C 166 78, 166 74, 163 68 Z" fill="#7dd3fc" stroke="#0284c7" stroke-width="1" />
          <path class="tear-drop tear-drop-2" d="M 197 68 C 194 74, 194 78, 197 78 C 200 78, 200 74, 197 68 Z" fill="#7dd3fc" stroke="#0284c7" stroke-width="1" />
          <!-- 委屈小鼻涕泡 -->
          <circle class="snot-bubble" cx="187" cy="74" r="4.2" fill="#e0f2fe" stroke="#38bdf8" stroke-width="1.3" opacity="0.9" />
        </g>
      </g>

      <!-- ========== 3. 右侧：亮青色厌世脸路人鱼 ========== -->
      <g
        class="fish fish-right"
        :class="{ 'is-petted': petted[2] }"
        @pointerdown.prevent
        @click="handleFishPet(2)"
      >
        <!-- 右侧青色背鳍 -->
        <path
          d="M 320 56 C 335 66, 338 94, 332 122 L 320 116 Z"
          fill="#5cd6eb"
          stroke="#1e293b"
          stroke-width="2.4"
          stroke-linejoin="round"
        />
        <!-- 亮青色头部 -->
        <path
          d="M 259 114 C 259 54, 268 25, 293 25 C 316 25, 324 54, 324 114 Z"
          fill="#71e4f5"
          stroke="#1e293b"
          stroke-width="2.5"
          stroke-linejoin="round"
        />
        <!-- 侧脸粉红斑点 -->
        <circle cx="312" cy="70" r="2.6" fill="#ec4899" />
        <circle cx="318" cy="79" r="2.2" fill="#ec4899" />
        <circle cx="309" cy="84" r="2" fill="#ec4899" />

        <!-- 白色T恤 -->
        <path
          d="M 250 142 L 254 114 C 256 105, 270 102, 292 102 C 314 102, 326 105, 328 114 L 332 142 Z"
          fill="#ffffff"
          stroke="#1e293b"
          stroke-width="2.5"
          stroke-linejoin="round"
        />

        <!-- 眼睛（粗眉 + 半睁厌世眼） -->
        <g class="eyes-group" :class="{ 'is-blinking': blinking[2] }">
          <circle
            :ref="(el) => setEyeSocketRef(4, el)"
            cx="281"
            cy="58"
            r="10"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-right-1)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[4]?.x ?? 0}px, ${pupilOffsets[4]?.y ?? 0}px)` }"
            >
              <circle cx="281" cy="61" r="3.6" fill="#1e293b" />
            </g>
            <path d="M 269 46 H 293 V 57 H 269 Z" fill="#71e4f5" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="281" cy="58" r="10" fill="none" stroke="#1e293b" stroke-width="2.3" />

          <circle
            :ref="(el) => setEyeSocketRef(5, el)"
            cx="303"
            cy="58"
            r="10"
            fill="#ffffff"
            stroke="#1e293b"
            stroke-width="2.3"
          />
          <g :clip-path="`url(#${uid}-right-2)`">
            <g
              class="pupil"
              :style="{ transform: `translate(${pupilOffsets[5]?.x ?? 0}px, ${pupilOffsets[5]?.y ?? 0}px)` }"
            >
              <circle cx="303" cy="61" r="3.6" fill="#1e293b" />
            </g>
            <path d="M 291 46 H 315 V 57 H 291 Z" fill="#71e4f5" stroke="#1e293b" stroke-width="2.2" />
          </g>
          <circle cx="303" cy="58" r="10" fill="none" stroke="#1e293b" stroke-width="2.3" />

          <!-- 标志性粗黑眉毛 -->
          <path d="M 269 44 L 289 41" stroke="#1e293b" stroke-width="4" stroke-linecap="round" />
          <path d="M 295 41 L 315 44" stroke="#1e293b" stroke-width="4" stroke-linecap="round" />
        </g>

        <!-- 下垂大厚嘴唇 -->
        <path
          d="M 262 88 C 266 76, 304 75, 314 88 C 317 92, 311 95, 298 92 C 282 88, 266 94, 262 88 Z"
          fill="#f7c8bd"
          stroke="#1e293b"
          stroke-width="2.2"
        />
        <path d="M 265 88 Q 288 81 311 89" fill="none" stroke="#1e293b" stroke-width="1.7" stroke-linecap="round" />

        <!-- 手（条纹亮青鱼鳍手） -->
        <g class="fin fin-right-1">
          <ellipse cx="0" cy="0" rx="13" ry="10" fill="#71e4f5" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -5 -7 V 7 M 0 -9 V 9 M 5 -7 V 7" stroke="#22b8cf" stroke-width="1.8" stroke-linecap="round" />
        </g>
        <g class="fin fin-right-2">
          <ellipse cx="0" cy="0" rx="13" ry="10" fill="#71e4f5" stroke="#1e293b" stroke-width="2.3" />
          <path d="M -5 -7 V 7 M 0 -9 V 9 M 5 -7 V 7" stroke="#22b8cf" stroke-width="1.8" stroke-linecap="round" />
        </g>

        <!-- 打人后的红色生气符号（点击抚摸右鱼后恢复正常） -->
        <g
          v-if="isRightAngry"
          class="anger-mark"
          transform="translate(308, 12)"
          stroke="#ef4444"
          stroke-width="2.3"
          stroke-linecap="round"
          fill="none"
        >
          <path d="M 0 4 Q 4 4 4 0 M 9 0 Q 9 4 13 4 M 0 9 Q 4 9 4 13 M 9 13 Q 9 9 13 9" />
        </g>
      </g>

      <!-- 被打时的漫画撞击星花 -->
      <g v-if="showBonkStar" class="bonk-star">
        <path
          d="M 206 32 L 210 41 L 220 40 L 213 47 L 218 56 L 208 51 L 200 57 L 202 48 L 194 42 L 204 41 Z"
          fill="#fde047"
          stroke="#1e293b"
          stroke-width="2"
          stroke-linejoin="round"
        />
      </g>
    </svg>
  </div>
</template>

<style scoped>
.login-mascots {
  width: 100%;
  max-width: 348px;
  margin: 0 auto -2px;
  pointer-events: none;
  user-select: none;
  position: relative;
  z-index: 2;
}

.mascots-svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
}

.login-mascots.is-interactive .fish {
  pointer-events: auto;
  cursor: pointer;
}

.login-mascots.is-dialog-hidden .fish {
  pointer-events: none;
}

.fish {
  transform-box: fill-box;
  transform-origin: bottom center;
}

.fish.is-petted {
  animation: fish-pet-bounce 0.36s cubic-bezier(0.34, 1.56, 0.64, 1);
}

@keyframes fish-pet-bounce {
  0% {
    transform: scale(1, 1);
  }
  30% {
    transform: scale(1.06, 0.92);
  }
  65% {
    transform: scale(0.97, 1.04);
  }
  100% {
    transform: scale(1, 1);
  }
}

.anger-mark {
  transform-box: fill-box;
  transform-origin: center;
  animation: anger-pulse 1.2s ease-in-out infinite;
}

@keyframes anger-pulse {
  0%,
  100% {
    transform: translate(308px, 12px) scale(1);
  }
  50% {
    transform: translate(308px, 12px) scale(1.12);
  }
}

.pet-effects-layer {
  position: absolute;
  inset: 0;
  overflow: visible;
  pointer-events: none;
  z-index: 4;
}

.pet-effect-anchor {
  position: absolute;
  width: 0;
  height: 0;
  overflow: visible;
}

.pet-danmaku {
  position: absolute;
  left: 0;
  top: -12px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 9px 3px 7px;
  border-radius: 999px;
  background: rgba(255, 253, 249, 0.96);
  border: 1.5px solid #fda4af;
  box-shadow: 0 4px 12px rgba(244, 63, 94, 0.16);
  color: #e11d48;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: 0.02em;
  white-space: nowrap;
  transform: translate(-50%, 0);
  animation: pet-danmaku-float 1.15s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}

.pet-danmaku-heart {
  width: 13px;
  height: 13px;
  flex-shrink: 0;
}

@keyframes pet-danmaku-float {
  0% {
    opacity: 0;
    transform: translate(calc(-50% + var(--drift-x, 0px)), 8px) scale(0.76);
  }
  18% {
    opacity: 1;
    transform: translate(calc(-50% + var(--drift-x, 0px)), -6px) scale(1.04);
  }
  32% {
    opacity: 1;
    transform: translate(calc(-50% + var(--drift-x, 0px)), -14px) scale(1);
  }
  75% {
    opacity: 0.92;
    transform: translate(calc(-50% + var(--drift-x, 0px)), -44px) scale(1);
  }
  100% {
    opacity: 0;
    transform: translate(calc(-50% + var(--drift-x, 0px)), -68px) scale(0.95);
  }
}

.pet-heart {
  position: absolute;
  left: 0;
  top: 0;
  width: 20px;
  height: 20px;
  opacity: 0;
  animation: pet-heart-float 0.98s ease-out forwards;
}

@keyframes pet-heart-float {
  0% {
    opacity: 0;
    transform: translate(calc(-50% + var(--hx, 0px)), calc(var(--hy, 0px) + 6px)) scale(0.3);
  }
  22% {
    opacity: 1;
    transform: translate(calc(-50% + var(--hx, 0px)), calc(var(--hy, 0px) - 8px))
      scale(calc(var(--hscale, 1) * 1.12));
  }
  55% {
    opacity: 0.95;
    transform: translate(
        calc(-50% + var(--hx, 0px) + var(--hsway, 0px)),
        calc(var(--hy, 0px) - 24px)
      )
      scale(var(--hscale, 1));
  }
  100% {
    opacity: 0;
    transform: translate(
        calc(-50% + var(--hx, 0px) + var(--hsway, 0px) * 1.3),
        calc(var(--hy, 0px) - 44px)
      )
      scale(calc(var(--hscale, 1) * 0.85));
  }
}

.bubbles circle {
  fill: rgba(69, 133, 245, 0.2);
  stroke: rgba(69, 133, 245, 0.48);
  stroke-width: 1.4;
  animation: bubble-float 4.2s ease-in-out infinite;
}

.bubbles circle:nth-child(2) {
  animation-delay: 0.9s;
}

.bubbles circle:nth-child(3) {
  animation-delay: 1.6s;
}

.bubbles circle:nth-child(4) {
  animation-delay: 2.3s;
}

@keyframes bubble-float {
  0%,
  100% {
    transform: translateY(0);
    opacity: 0.75;
  }
  50% {
    transform: translateY(-5px);
    opacity: 1;
  }
}

.pupil {
  transition: transform 0.08s ease-out;
}

.eyes-group {
  transform-box: fill-box;
  transform-origin: center;
  transition: transform 0.1s ease;
}

.eyes-group.is-blinking {
  transform: scaleY(0.12);
}

.fin {
  transition: transform 0.3s cubic-bezier(0.34, 1.56, 0.64, 1);
}

/* 默认状态：双手搭在登录卡片顶部边缘 */
.fin-left-1 {
  transform: translate(36px, 132px) rotate(-12deg);
}
.fin-left-2 {
  transform: translate(102px, 132px) rotate(12deg);
}
.fin-center-1 {
  transform: translate(144px, 132px) rotate(-12deg);
}
.fin-center-2 {
  transform: translate(216px, 132px) rotate(12deg);
}
.fin-right-1 {
  transform: translate(256px, 132px) rotate(-12deg);
}
.fin-right-2 {
  transform: translate(324px, 132px) rotate(12deg);
}

/* 捂眼状态：所有鱼双手抬起精准遮住双眼 */
.login-mascots.is-hiding .fin-left-1,
.login-mascots.is-peeking .fin-left-1 {
  transform: translate(56px, 56px) rotate(16deg);
}
.login-mascots.is-hiding .fin-left-2,
.login-mascots.is-peeking .fin-left-2 {
  transform: translate(80px, 56px) rotate(-16deg);
}
.login-mascots.is-hiding .fin-center-1,
.login-mascots.is-peeking .fin-center-1 {
  transform: translate(167px, 50px) rotate(16deg);
}
.login-mascots.is-hiding .fin-center-2,
.login-mascots.is-peeking .fin-center-2 {
  transform: translate(193px, 50px) rotate(-16deg);
}
.login-mascots.is-hiding .fin-right-1,
.login-mascots.is-peeking .fin-right-1 {
  transform: translate(279px, 58px) rotate(16deg);
}
.login-mascots.is-hiding .fin-right-2,
.login-mascots.is-peeking .fin-right-2 {
  transform: translate(305px, 58px) rotate(-16deg);
}

/* 偷看状态（点击显示密码且还没被打哭或安抚时）：左右两条鱼继续捂眼，只有中间那条鱼故意漏出一只眼偷看 */
.login-mascots.is-peeking:not(.is-middle-crying):not(.is-middle-behaving) .fin-center-2 {
  transform: translate(216px, 132px) rotate(12deg);
}

/* 登录报错时的轻微摇头反馈 */
.login-mascots.mood-error .mascots-svg {
  animation: mascot-shake 0.42s ease-in-out;
}

/* 右侧厌世鱼挥手打中间黄色鱼 */
.login-mascots.is-slapping .fin-right-1 {
  transform: translate(208px, 44px) rotate(-32deg) scale(1.16);
  transition: transform 0.16s cubic-bezier(0.22, 1, 0.36, 1);
}

.login-mascots.is-slapping .fish-center {
  transform: translateX(-5px) rotate(-2.5deg);
  transform-box: fill-box;
  transform-origin: bottom center;
  transition: transform 0.15s ease-out;
}

/* 被打哭后：缩脖子 + 周期性抽泣抖动 */
.login-mascots.is-middle-crying:not(.is-slapping) .fish-center {
  transform: translateY(5px);
  transform-box: fill-box;
  transform-origin: bottom center;
  animation: sob-shiver 1.6s ease-in-out infinite;
}

@keyframes sob-shiver {
  0%,
  72%,
  100% {
    transform: translateY(5px);
  }
  78% {
    transform: translateY(7px) rotate(-0.8deg);
  }
  84% {
    transform: translateY(4.5px) rotate(0.8deg);
  }
  90% {
    transform: translateY(6.5px);
  }
}

.sad-cloud {
  animation: cloud-bob 2.4s ease-in-out infinite;
}

@keyframes cloud-bob {
  0%,
  100% {
    transform: translate(154px, 4px);
  }
  50% {
    transform: translate(154px, 1px);
  }
}

.snot-bubble {
  transform-box: fill-box;
  transform-origin: top left;
  animation: snot-breath 1.6s ease-in-out infinite;
}

@keyframes snot-breath {
  0%,
  100% {
    transform: scale(0.75);
    opacity: 0.7;
  }
  50% {
    transform: scale(1.22);
    opacity: 0.95;
  }
}

.bonk-star {
  transform-box: fill-box;
  transform-origin: center;
  animation: bonk-pop 0.32s ease-out;
}

@keyframes bonk-pop {
  0% {
    transform: scale(0.4) rotate(-15deg);
    opacity: 0;
  }
  45% {
    transform: scale(1.15) rotate(8deg);
    opacity: 1;
  }
  100% {
    transform: scale(0.95) rotate(0deg);
    opacity: 0;
  }
}

.tear-drop {
  animation: tear-fall 1.05s ease-in infinite;
}

.tear-drop-2 {
  animation-delay: 0.48s;
}

@keyframes tear-fall {
  0% {
    transform: translateY(0) scale(0.85);
    opacity: 0.95;
  }
  80% {
    transform: translateY(26px) scale(1.05);
    opacity: 0.9;
  }
  100% {
    transform: translateY(34px) scale(0.8);
    opacity: 0;
  }
}

@keyframes mascot-shake {
  0%,
  100% {
    transform: translateX(0);
  }
  20% {
    transform: translateX(-6px);
  }
  40% {
    transform: translateX(6px);
  }
  60% {
    transform: translateX(-4px);
  }
  80% {
    transform: translateX(4px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .bubbles circle,
  .login-mascots.mood-error .mascots-svg {
    animation: none;
  }
  .fin,
  .pupil,
  .eyes-group {
    transition: none;
  }
}
</style>

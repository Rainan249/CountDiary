<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { login, register } from '@/api'
import LoginMascots, { type MascotMode, type MascotMood } from '@/components/LoginMascots.vue'
import { useAiChatStore } from '@/stores/aiChat'
import { resetClientSession } from '@/utils/session'
import { setRole, setToken } from '@/utils/token'
import type { LoginResult, UserRole } from '@/types'

const router = useRouter()
const route = useRoute()
const tab = ref<'login' | 'register'>('login')
const loading = ref(false)
const loginFormRef = ref<FormInstance>()
const registerFormRef = ref<FormInstance>()

const passwordFocused = ref(false)
const passwordVisible = ref(false)
const mascotMood = ref<MascotMood>('idle')
const showcaseTab = ref<'ai' | 'vault' | 'analytics'>('ai')
const selectedPromptIdx = ref(0)

const AI_SHOWCASE_EXAMPLES = [
  {
    chip: '食堂麻辣烫 18.5',
    prompt: '中午二食堂吃麻辣烫花了 18.5 元',
    cat: '餐饮美食 · 二食堂麻辣烫',
    mood: '刚需日常',
    time: '今日 12:15 · AI 工具直连入库',
    amount: '-¥18.50',
    remain: '68%',
    kind: 'food' as const,
  },
  {
    chip: '考前冰美式 22',
    prompt: '考前喝杯冰美式犒劳自己，花了 22 元',
    cat: '零食饮料 · 瑞幸冰美式',
    mood: '犒劳自己',
    time: '今日 14:40 · AI 工具直连入库',
    amount: '-¥22.00',
    remain: '66%',
    kind: 'coffee' as const,
  },
  {
    chip: '考研真题 45.8',
    prompt: '买了本考研真题资料，总共 45.8 元',
    cat: '学习资料 · 考研真题合集',
    mood: '学习提升',
    time: '今日 16:05 · AI 工具直连入库',
    amount: '-¥45.80',
    remain: '62%',
    kind: 'book' as const,
  },
] as const

const activeShowcaseExample = computed(
  () => AI_SHOWCASE_EXAMPLES[selectedPromptIdx.value] ?? AI_SHOWCASE_EXAMPLES[0],
)

let moodTimer: number | null = null

onBeforeUnmount(() => {
  if (moodTimer !== null) {
    window.clearTimeout(moodTimer)
  }
})

const mascotMode = computed<MascotMode>(() => {
  if (passwordVisible.value) return 'peeking'
  if (passwordFocused.value) return 'hiding'
  return 'tracking'
})

function triggerErrorMood(): void {
  mascotMood.value = 'error'
  if (moodTimer !== null) window.clearTimeout(moodTimer)
  moodTimer = window.setTimeout(() => {
    mascotMood.value = 'idle'
    moodTimer = null
  }, 500)
}

function syncPasswordInputState(container: EventTarget | null): void {
  if (!(container instanceof HTMLElement)) return
  const input = container.querySelector('input')
  passwordVisible.value = input?.type === 'text'
}

let pointerInsidePasswordWrap = false

function onPasswordPointerDown(): void {
  pointerInsidePasswordWrap = true
  window.setTimeout(() => {
    pointerInsidePasswordWrap = false
  }, 200)
}

function onPasswordFocusIn(event: FocusEvent): void {
  passwordFocused.value = true
  syncPasswordInputState(event.currentTarget)
}

function onPasswordFocusOut(event: FocusEvent): void {
  const current = event.currentTarget
  if (!(current instanceof HTMLElement)) return
  if (event.relatedTarget instanceof Node && current.contains(event.relatedTarget)) {
    return
  }
  window.setTimeout(() => {
    if (pointerInsidePasswordWrap || current.contains(document.activeElement)) {
      syncPasswordInputState(current)
      return
    }
    passwordFocused.value = false
    syncPasswordInputState(current)
  }, 0)
}

function onPasswordClick(event: MouseEvent): void {
  const target = event.currentTarget
  void nextTick(() => {
    syncPasswordInputState(target)
  })
}

watch(tab, () => {
  passwordFocused.value = false
  passwordVisible.value = false
})

const loginForm = reactive({
  username: '',
  password: '',
})

const registerForm = reactive({
  username: '',
  password: '',
  nickname: '',
})

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const registerRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{4,32}$/, message: '4-32 位字母、数字或下划线', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6-20 位', trigger: 'blur' },
  ],
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    {
      validator: (_rule, value: unknown, callback) => {
        if (typeof value !== 'string' || !value.trim()) {
          callback(new Error('昵称不能仅为空格'))
          return
        }
        if (value.trim().length > 32) {
          callback(new Error('昵称最多 32 个字符'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

function resolveSafeRedirect(role: UserRole): string | null {
  const raw = route.query.redirect
  if (typeof raw !== 'string') return null
  const target = raw.trim()
  if (!/^\/(?!\/)/.test(target)) return null
  if (target.startsWith('/login')) return null
  if (role !== 1 && target.startsWith('/admin')) return null
  return target
}

function redirectAfterLogin(role: UserRole): void {
  if (role === 1) {
    void router.push({ name: 'admin' })
    return
  }
  const target = resolveSafeRedirect(role)
  if (target) {
    void router.push(target)
    return
  }
  void router.push({ name: 'dashboard' })
}

const defaultPwdDialogOpen = ref(false)
let pendingAuthResult: LoginResult | null = null
let pendingWelcomeText = ''

function goChangePassword(): void {
  defaultPwdDialogOpen.value = false
  pendingAuthResult = null
  void router.push({ name: 'profile' })
}

function skipChangePassword(): void {
  defaultPwdDialogOpen.value = false
  const result = pendingAuthResult
  const welcome = pendingWelcomeText
  pendingAuthResult = null
  if (!result) return
  ElMessage.success(welcome)
  redirectAfterLogin(result.role)
}

async function handleAuthSuccess(result: LoginResult, welcomeMessage: string): Promise<void> {
  resetClientSession()
  setToken(result.token)
  setRole(result.role ?? 0)
  useAiChatStore().bindUser(result.userId)

  if (result.defaultPassword) {
    pendingAuthResult = result
    pendingWelcomeText = welcomeMessage
    defaultPwdDialogOpen.value = true
    return
  }

  ElMessage.success(welcomeMessage)
  redirectAfterLogin(result.role)
}

async function submitLogin(): Promise<void> {
  const valid = await loginFormRef.value?.validate().catch(() => false)
  if (!valid) {
    triggerErrorMood()
    return
  }
  loading.value = true
  try {
    const result = await login({ username: loginForm.username.trim(), password: loginForm.password })
    await handleAuthSuccess(result, `欢迎回来，${result.nickname}`)
  } catch {
    triggerErrorMood()
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function submitRegister(): Promise<void> {
  const valid = await registerFormRef.value?.validate().catch(() => false)
  if (!valid) {
    triggerErrorMood()
    return
  }
  loading.value = true
  try {
    await register({
      username: registerForm.username.trim(),
      password: registerForm.password,
      nickname: registerForm.nickname.trim(),
    })
    const result = await login({
      username: registerForm.username.trim(),
      password: registerForm.password,
    })
    await handleAuthSuccess(result, '注册成功，已为你登录')
  } catch {
    triggerErrorMood()
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <main class="login-stage">
      <section class="login-intro">
        <div class="login-intro-content">
          <div class="brand">
            <div class="brand-mark" aria-hidden="true">
              <svg viewBox="0 0 48 48" xmlns="http://www.w3.org/2000/svg">
                <rect x="10" y="8" width="29" height="34" rx="7" fill="#DFD7C8" />
                <path
                  d="M 17 37 V 44.5 L 20.5 42 L 24 44.5 V 37 Z"
                  fill="#F59E0B"
                  stroke="#1E1E1E"
                  stroke-width="2"
                  stroke-linejoin="round"
                />
                <rect
                  x="7.5"
                  y="5.5"
                  width="29"
                  height="34"
                  rx="7"
                  fill="#FFFDF9"
                  stroke="#1E1E1E"
                  stroke-width="2.2"
                />
                <path
                  d="M 14.5 5.5 H 14 C 10.41 5.5 7.5 8.41 7.5 12 V 33 C 7.5 36.59 10.41 39.5 14 39.5 H 14.5 V 5.5 Z"
                  fill="#FDE68A"
                  stroke="#1E1E1E"
                  stroke-width="2.2"
                  stroke-linejoin="round"
                />
                <circle
                  cx="25.5"
                  cy="22.5"
                  r="7.8"
                  fill="#F59E0B"
                  stroke="#1E1E1E"
                  stroke-width="2"
                />
                <path
                  d="M 25.5 17.5 L 26.8 21.2 L 30.5 22.5 L 26.8 23.8 L 25.5 27.5 L 24.2 23.8 L 20.5 22.5 L 24.2 21.2 Z"
                  fill="#FFFDF9"
                />
                <path
                  d="M 40 5 L 41.2 8.3 L 44.5 9.5 L 41.2 10.7 L 40 14 L 38.8 10.7 L 35.5 9.5 L 38.8 8.3 Z"
                  fill="#FDE68A"
                  stroke="#1E1E1E"
                  stroke-width="1.6"
                  stroke-linejoin="round"
                />
              </svg>
            </div>
            <div class="brand-text">
              <h1>CountDiary</h1>
              <p>学生日常记账与 AI 复盘手账</p>
            </div>
          </div>

          <div class="login-badge-row">
            <span class="login-badge">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M12 3l1.9 4.6L18.5 9.5l-4.6 1.9L12 16l-1.9-4.6L5.5 9.5l4.6-1.9L12 3z" />
              </svg>
              Spring AI 对话记账
            </span>
            <span class="login-subbadge">预算预警 · 独立小金库 · 6 维复盘</span>
          </div>

          <h2>
            把校园生活<br />
            记成一笔<span class="login-highlight">明白账</span>
          </h2>
          <p class="login-lead">
            从早八咖啡、食堂拼单到兼职攒钱心愿，随口一句就能记账归类；生活费与存钱目标彻底分开，月底每一笔花销都有迹可循。
          </p>

          <!-- 可交互三合一「手账实景台」 -->
          <div class="notebook-showcase">
            <div class="notebook-tape" aria-hidden="true">DAILY LEDGER · 2026</div>

            <div class="showcase-tabs" role="tablist" aria-label="系统核心特色预览">
              <button
                class="showcase-tab"
                :class="{ 'is-active': showcaseTab === 'ai' }"
                type="button"
                @click="showcaseTab = 'ai'"
              >
                <span class="tab-dot" />
                AI 记账小票
              </button>
              <button
                class="showcase-tab"
                :class="{ 'is-active': showcaseTab === 'vault' }"
                type="button"
                @click="showcaseTab = 'vault'"
              >
                <span class="tab-dot" />
                预算与小金库
              </button>
              <button
                class="showcase-tab"
                :class="{ 'is-active': showcaseTab === 'analytics' }"
                type="button"
                @click="showcaseTab = 'analytics'"
              >
                <span class="tab-dot" />
                复盘与打卡
              </button>
            </div>

            <div class="showcase-body">
              <div v-if="showcaseTab === 'ai'" class="tab-pane is-active">
                <div class="prompt-chips">
                  <button
                    v-for="(item, idx) in AI_SHOWCASE_EXAMPLES"
                    :key="item.chip"
                    class="prompt-chip"
                    :class="{ 'is-active': selectedPromptIdx === idx }"
                    type="button"
                    @click="selectedPromptIdx = idx"
                  >
                    {{ item.chip }}
                  </button>
                </div>

                <div class="ai-chat-bubble-row">
                  <span class="ai-user-bubble">{{ activeShowcaseExample.prompt }}</span>
                </div>

                <div class="receipt-ticket">
                  <div class="receipt-top">
                    <span>COUNTDIARY · 自动入账小票</span>
                    <span class="receipt-status">已计入本月生活费</span>
                  </div>
                  <div class="receipt-main">
                    <div class="receipt-left">
                      <span class="receipt-icon" aria-hidden="true">
                        <svg v-if="activeShowcaseExample.kind === 'food'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                          <path d="M3 12h18" />
                          <path d="M5 12a7 7 0 0 0 14 0" />
                          <path d="M9 5v3M15 5v3" />
                        </svg>
                        <svg v-else-if="activeShowcaseExample.kind === 'coffee'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                          <path d="M17 8h1a4 4 0 0 1 0 8h-1" />
                          <path d="M3 8h14v9a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4Z" />
                          <path d="M6 2v3M10 2v3M14 2v3" />
                        </svg>
                        <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                          <path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20" />
                        </svg>
                      </span>
                      <div>
                        <div class="receipt-cat">{{ activeShowcaseExample.cat }}</div>
                        <div class="receipt-meta">
                          <span class="mood-pill">{{ activeShowcaseExample.mood }}</span>
                          <span>{{ activeShowcaseExample.time }}</span>
                        </div>
                      </div>
                    </div>
                    <div class="receipt-amt">{{ activeShowcaseExample.amount }}</div>
                  </div>
                  <div class="receipt-barcode">
                    <span>本月餐饮预算剩余 <strong>{{ activeShowcaseExample.remain }}</strong></span>
                    <span>连续记账 <strong>12 天</strong></span>
                  </div>
                </div>
              </div>

              <div v-else-if="showcaseTab === 'vault'" class="tab-pane is-active">
                <div class="split-cards">
                  <div class="mini-panel">
                    <div>
                      <div class="mini-panel-head">
                        <span>本月生活费额度</span>
                        <span class="mini-tag blue">正常 · 29.7%</span>
                      </div>
                      <div class="mini-figure">¥843.22</div>
                      <div class="mini-sub">月预算 ¥1,200 · 本月已花 ¥356.78</div>
                      <div class="mini-bar-track">
                        <div class="mini-bar-fill" style="width: 29.7%" />
                      </div>
                    </div>
                    <div class="mini-foot">
                      <span>剩余日均可用</span>
                      <strong>¥46.85 / 天</strong>
                    </div>
                  </div>

                  <div class="mini-panel">
                    <div>
                      <div class="mini-panel-head">
                        <span>小金库 · 毕业旅行</span>
                        <span class="mini-tag butter">独立隔离</span>
                      </div>
                      <div class="mini-figure">¥1,880.00</div>
                      <div class="mini-sub">心愿目标 ¥3,000 · 兼职与结余转入</div>
                      <div class="mini-bar-track">
                        <div class="mini-bar-fill butter" style="width: 62.7%" />
                      </div>
                    </div>
                    <div class="mini-foot">
                      <span>上月结余归集</span>
                      <strong>+¥210.00 已入库</strong>
                    </div>
                  </div>
                </div>
              </div>

              <div v-else class="tab-pane is-active">
                <div class="insight-grid">
                  <div class="donut-card">
                    <svg width="104" height="104" viewBox="0 0 120 120" aria-hidden="true">
                      <circle cx="60" cy="60" r="44" fill="none" stroke="var(--line-soft)" stroke-width="16" />
                      <circle
                        cx="60"
                        cy="60"
                        r="44"
                        fill="none"
                        stroke="var(--brand)"
                        stroke-width="16"
                        stroke-dasharray="116 160"
                        stroke-dashoffset="0"
                        transform="rotate(-90 60 60)"
                      />
                      <circle
                        cx="60"
                        cy="60"
                        r="44"
                        fill="none"
                        stroke="#f59e0b"
                        stroke-width="16"
                        stroke-dasharray="64 212"
                        stroke-dashoffset="-116"
                        transform="rotate(-90 60 60)"
                      />
                      <circle
                        cx="60"
                        cy="60"
                        r="44"
                        fill="none"
                        stroke="#4a7c66"
                        stroke-width="16"
                        stroke-dasharray="50 226"
                        stroke-dashoffset="-180"
                        transform="rotate(-90 60 60)"
                      />
                      <text x="60" y="56" text-anchor="middle" font-size="11" fill="var(--muted)" font-weight="600">本月支出</text>
                      <text x="60" y="73" text-anchor="middle" font-size="13" fill="var(--ink)" font-weight="800">¥356.7</text>
                    </svg>
                    <div class="donut-legend">
                      <div class="legend-item">
                        <span class="legend-left"><span class="swatch" style="background: var(--brand)" />餐饮美食</span>
                        <strong>42%</strong>
                      </div>
                      <div class="legend-item">
                        <span class="legend-left"><span class="swatch" style="background: #f59e0b" />学习资料</span>
                        <strong>23%</strong>
                      </div>
                      <div class="legend-item">
                        <span class="legend-left"><span class="swatch" style="background: #4a7c66" />生活日用</span>
                        <strong>18%</strong>
                      </div>
                      <div class="legend-item">
                        <span class="legend-left"><span class="swatch" style="background: var(--line)" />交通社交</span>
                        <strong>17%</strong>
                      </div>
                    </div>
                  </div>

                  <div class="streak-card">
                    <div>
                      <div class="streak-top">
                        <span>记账热力与打卡</span>
                        <span>+8 零消费日</span>
                      </div>
                      <div class="streak-num">连续 12 天</div>
                      <div class="streak-desc">已点亮「周持之以恒」「省钱小能手」徽章</div>
                    </div>
                    <div class="heat-cells" aria-hidden="true">
                      <span class="heat-cell is-c1" />
                      <span class="heat-cell is-c2" />
                      <span class="heat-cell is-c3" />
                      <span class="heat-cell is-c4" />
                      <span class="heat-cell is-c2" />
                      <span class="heat-cell is-c5" />
                      <span class="heat-cell is-c6" />
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- 统一手账索引条（替代三个零散小圆角框） -->
          <div class="feature-index-bar" aria-label="系统核心保障与工具">
            <div class="feature-index-item">
              <span class="feature-index-icon is-butter" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="3" y="4" width="18" height="16" rx="3" />
                  <circle cx="9" cy="10" r="1.5" />
                  <path d="m21 15-4.5-4.5L9 18" />
                </svg>
              </span>
              <div class="feature-index-text">
                <strong>凭证图鉴留存</strong>
                <span>鉴权流式大图预览</span>
              </div>
            </div>

            <div class="feature-index-item">
              <span class="feature-index-icon is-brand" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="3" y="5" width="18" height="16" rx="3" />
                  <path d="M16 3v4M8 3v4M3 10h18" />
                  <path d="m9 15 2 2 4-4" />
                </svg>
              </span>
              <div class="feature-index-text">
                <strong>固定支出提醒</strong>
                <span>到期账单一键入账</span>
              </div>
            </div>

            <div class="feature-index-item">
              <span class="feature-index-icon is-sage" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z" />
                  <path d="M14 2v6h6M8 13h8M8 17h5" />
                </svg>
              </span>
              <div class="feature-index-text">
                <strong>Excel 双表导入</strong>
                <span>动态分类防错校验</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="login-form-side">
      <div class="login-card-stage">
        <LoginMascots
          :mode="mascotMode"
          :mood="mascotMood"
          :class="{ 'is-dialog-hidden': defaultPwdDialogOpen }"
        />
        <div class="login-card">
          <div class="login-card-head">
            <h3>进入你的账本</h3>
          </div>

          <el-tabs v-model="tab" class="login-tabs">
            <el-tab-pane label="登录" name="login">
              <el-form
                ref="loginFormRef"
                :model="loginForm"
                :rules="loginRules"
                label-position="top"
                @submit.prevent="submitLogin"
              >
                <el-form-item label="用户名" prop="username">
                  <el-input v-model="loginForm.username" size="large" placeholder="请输入用户名">
                    <template #prefix>
                      <svg class="login-input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2" />
                        <circle cx="12" cy="7" r="4" />
                      </svg>
                    </template>
                  </el-input>
                </el-form-item>
                <el-form-item label="密码" prop="password">
                  <div
                    class="password-field-wrap"
                    @pointerdown="onPasswordPointerDown"
                    @focusin="onPasswordFocusIn"
                    @focusout="onPasswordFocusOut"
                    @click="onPasswordClick"
                  >
                    <el-input
                      v-model="loginForm.password"
                      size="large"
                      type="password"
                      show-password
                      placeholder="请输入密码"
                      @keyup.enter="submitLogin"
                    >
                      <template #prefix>
                        <svg class="login-input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                          <rect x="3" y="11" width="18" height="11" rx="2" ry="2" />
                          <path d="M7 11V7a5 5 0 0 1 10 0v4" />
                        </svg>
                      </template>
                    </el-input>
                  </div>
                </el-form-item>
                <el-button type="primary" size="large" class="login-submit" :loading="loading" @click="submitLogin">
                  进入账本
                </el-button>
              </el-form>
            </el-tab-pane>

            <el-tab-pane label="注册" name="register">
              <el-form
                ref="registerFormRef"
                :model="registerForm"
                :rules="registerRules"
                label-position="top"
              >
                <el-form-item label="用户名" prop="username">
                  <el-input v-model="registerForm.username" size="large" placeholder="4-32 位字母/数字/下划线">
                    <template #prefix>
                      <svg class="login-input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2" />
                        <circle cx="12" cy="7" r="4" />
                      </svg>
                    </template>
                  </el-input>
                </el-form-item>
                <el-form-item label="昵称" prop="nickname">
                  <el-input v-model="registerForm.nickname" size="large" placeholder="显示在账本里的名字">
                    <template #prefix>
                      <svg class="login-input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <circle cx="12" cy="12" r="10" />
                        <path d="M8 14s1.5 2 4 2 4-2 4-2" />
                        <line x1="9" y1="9" x2="9.01" y2="9" />
                        <line x1="15" y1="9" x2="15.01" y2="9" />
                      </svg>
                    </template>
                  </el-input>
                </el-form-item>
                <el-form-item label="密码" prop="password">
                  <div
                    class="password-field-wrap"
                    @pointerdown="onPasswordPointerDown"
                    @focusin="onPasswordFocusIn"
                    @focusout="onPasswordFocusOut"
                    @click="onPasswordClick"
                  >
                    <el-input
                      v-model="registerForm.password"
                      size="large"
                      type="password"
                      show-password
                      placeholder="6-20 位"
                    >
                      <template #prefix>
                        <svg class="login-input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                          <rect x="3" y="11" width="18" height="11" rx="2" ry="2" />
                          <path d="M7 11V7a5 5 0 0 1 10 0v4" />
                        </svg>
                      </template>
                    </el-input>
                  </div>
                </el-form-item>
                <el-button type="primary" size="large" class="login-submit" :loading="loading" @click="submitRegister">
                  注册并登录
                </el-button>
              </el-form>
            </el-tab-pane>
          </el-tabs>
        </div>
      </div>
      </section>
    </main>

    <el-dialog
      v-model="defaultPwdDialogOpen"
      width="min(410px, 92vw)"
      :show-close="false"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      align-center
      class="default-pwd-dialog"
    >
      <div class="dpd-body">
        <div class="dpd-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <rect x="3" y="11" width="18" height="11" rx="2" />
            <path d="M7 11V7a5 5 0 0 1 10 0v4" />
            <circle cx="12" cy="16" r="1" fill="currentColor" />
          </svg>
        </div>
        <h3 class="dpd-title">建议修改默认密码</h3>
        <p class="dpd-desc">
          当前账号仍在使用默认密码 <code class="dpd-code">123456</code>，为保障账本数据安全，建议立即前往设置页面修改密码。
        </p>
        <div class="dpd-actions">
          <button type="button" class="dpd-btn dpd-btn-secondary" @click="skipChangePassword">
            稍后再说
          </button>
          <button type="button" class="dpd-btn dpd-btn-primary" @click="goChangePassword">
            去修改密码
          </button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
:deep(.default-pwd-dialog) {
  border-radius: 16px;
  border: 1px solid var(--line);
  box-shadow: var(--shadow-pop);
  overflow: hidden;
}

:deep(.default-pwd-dialog .el-dialog__header) {
  display: none;
}

:deep(.default-pwd-dialog .el-dialog__body) {
  padding: 26px 24px 22px;
}

.login-card-stage :deep(.login-mascots) {
  transition: opacity 0.2s ease;
}

.login-card-stage :deep(.login-mascots.is-dialog-hidden) {
  opacity: 0;
  pointer-events: none;
}

.dpd-body {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.dpd-icon {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--butter-soft);
  border: 1px solid var(--butter-line);
  color: var(--ink);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
}

.dpd-icon svg {
  width: 22px;
  height: 22px;
}

.dpd-title {
  margin: 0 0 8px;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 600;
  color: var(--ink);
  letter-spacing: -0.015em;
}

.dpd-desc {
  margin: 0 0 22px;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--muted);
}

.dpd-code {
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--surface-soft);
  color: var(--ink);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12.5px;
  font-weight: 600;
}

.dpd-actions {
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.dpd-btn {
  height: 40px;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  outline: none;
  transition: background-color 0.16s ease, border-color 0.16s ease, transform 0.1s ease;
}

.dpd-btn:active {
  transform: scale(0.985);
}

.dpd-btn-secondary {
  background: var(--surface);
  border: 1px solid var(--line);
  color: var(--muted);
}

.dpd-btn-secondary:hover {
  background: var(--surface-soft);
  border-color: var(--muted-soft);
  color: var(--ink);
}

.dpd-btn-primary {
  background: var(--btn-primary-bg);
  border: 1px solid var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.dpd-btn-primary:hover {
  background: var(--btn-primary-hover);
  border-color: var(--btn-primary-hover);
}
</style>

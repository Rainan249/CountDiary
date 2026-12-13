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
            <p>学生日常记账与复盘</p>
          </div>
        </div>

        <span class="login-badge">AI 记账 · 月度复盘</span>
        <h2>
          把校园生活<br />
          记成一笔<span class="login-highlight">明白账</span>
        </h2>
        <p class="login-lead">
          从早八咖啡到夜宵拼单，随手说一句就能记账，月底生活费去向一目了然。
        </p>

        <div class="login-journal-card" aria-hidden="true">
          <!-- 顶栏 -->
          <div class="journal-card-head">
            <span class="journal-head-title">✨ AI 记账实时解析</span>
            <span class="journal-head-time">今日 · 12:15</span>
          </div>

          <!-- 中部记账演示 -->
          <div class="journal-card-body">
            <div class="journal-user-row">
              <span class="journal-user-bubble">中午食堂吃顿好的花了 18.5 元</span>
            </div>
            <div class="journal-parsed-row">
              <div class="journal-parsed-left">
                <span class="journal-cat-pill">🍜 餐饮美食</span>
                <span class="journal-budget-tag">已计入预算</span>
              </div>
              <span class="journal-amount">-¥18.50</span>
            </div>
          </div>

          <!-- 底部预算与打卡概览 -->
          <div class="journal-card-foot">
            <div class="journal-budget-col">
              <div class="journal-budget-label">
                本月餐饮预算剩余 <strong>68%</strong>
              </div>
              <div class="journal-progress-track">
                <div class="journal-progress-fill" style="width: 68%" />
              </div>
            </div>
            <div class="journal-streak-badge">🔥 连续零消费打卡 3 天</div>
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

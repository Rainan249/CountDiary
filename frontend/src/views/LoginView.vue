<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { login, register } from '@/api'
import LoginMascots, { type MascotMode, type MascotMood } from '@/components/LoginMascots.vue'
import { useAiChatStore } from '@/stores/aiChat'
import { resetClientSession } from '@/utils/session'
import { setRole, setToken } from '@/utils/token'
import type { UserRole } from '@/types'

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

async function submitLogin(): Promise<void> {
  const valid = await loginFormRef.value?.validate().catch(() => false)
  if (!valid) {
    triggerErrorMood()
    return
  }
  loading.value = true
  try {
    const result = await login({ username: loginForm.username.trim(), password: loginForm.password })
    resetClientSession()
    setToken(result.token)
    setRole(result.role ?? 0)
    useAiChatStore().bindUser(result.userId)
    ElMessage.success(`欢迎回来，${result.nickname}`)
    redirectAfterLogin(result.role)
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
    resetClientSession()
    setToken(result.token)
    setRole(result.role ?? 0)
    useAiChatStore().bindUser(result.userId)
    ElMessage.success('注册成功，已为你登录')
    redirectAfterLogin(result.role)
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
      <div class="brand">
        <div class="brand-mark" aria-hidden="true">
          <svg viewBox="0 0 1024 1024" xmlns="http://www.w3.org/2000/svg">
            <path d="M120.8 638.3h202.1c27.9 0 50.5 22.6 50.5 50.5s-22.6 50.5-50.5 50.5H120.8c-27.9 0-50.5-22.6-50.5-50.5s22.6-50.5 50.5-50.5zM120.8 461.5h202.1c27.9 0 50.5 22.6 50.5 50.5s-22.6 50.5-50.5 50.5H120.8c-27.9 0-50.5-22.6-50.5-50.5-0.1-27.9 22.6-50.5 50.5-50.5zM120.8 284.7h202.1c27.9 0 50.5 22.6 50.5 50.5s-22.6 50.5-50.5 50.5H120.8c-27.9 0-50.5-22.6-50.5-50.5-0.1-27.9 22.6-50.5 50.5-50.5z" fill="#4585F5" />
            <path d="M651.3 133.1h75.8V891h-75.8V133.1z" fill="#29CCB6" />
            <path d="M853.1 133.1V891h-581V133.1h581m0-101.1h-581c-55.8 0-101 45.2-101 101v758c0 55.8 45.2 101 101 101h581c55.8 0 101-45.2 101-101V133.1c0.1-55.8-45.2-101.1-101-101.1z" fill="#4585F5" />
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
        食堂、奶茶、校园网、室友聚餐——每一笔都自动进入月度复盘，预算快超支时提前提醒你。
      </p>

      <div class="login-showcase" aria-hidden="true">
        <!-- 卡片 A：AI 一句话记账演示 -->
        <article class="showcase-card showcase-card-a">
          <div class="showcase-bubble">“中午食堂吃顿好的花了 18.5 元”</div>
          <div class="showcase-parsed">
            <div class="showcase-tags">
              <span class="showcase-tag showcase-tag-amber">餐饮美食</span>
              <span class="showcase-tag showcase-tag-neutral">已计入本月预算</span>
            </div>
            <span class="showcase-amount">-¥18.50</span>
          </div>
        </article>

        <!-- 卡片 B：预算预警与打卡 -->
        <article class="showcase-card showcase-card-b">
          <div class="showcase-progress-head">
            <span class="showcase-progress-label">本月餐饮预算剩余 <strong>68%</strong></span>
            <span class="showcase-streak">🔥 连续零消费打卡 3 天</span>
          </div>
          <div class="showcase-progress-track">
            <div class="showcase-progress-fill" style="width: 68%" />
          </div>
        </article>
      </div>

      <p class="login-footnote">CountDiary · 专为校园生活打造的智能账本</p>
    </section>

    <section class="login-form-side">
      <div class="login-card-stage">
        <LoginMascots :mode="mascotMode" :mood="mascotMood" />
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
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { login, register } from '@/api'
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
  if (!valid) return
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
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    loading.value = false
  }
}

async function submitRegister(): Promise<void> {
  const valid = await registerFormRef.value?.validate().catch(() => false)
  if (!valid) return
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
      <h2>把校园生活<br />记成一笔明白账</h2>
      <p class="login-lead">
        食堂、奶茶、校园网、室友聚餐——每一笔都自动进入月度复盘，预算快超支时提前提醒你。
      </p>
      <ul class="login-points">
        <li>一句话 AI 记账，自动匹配 10 个日常支出分类</li>
        <li>预算预警、零消费打卡与分类排行</li>
        <li>月度诊断报告，告诉你钱花在了哪里</li>
      </ul>
      <p class="login-footnote">大学生智能日常记账与复盘工作台</p>
    </section>

    <section class="login-form-side">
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
                <el-input v-model="loginForm.username" size="large" placeholder="请输入用户名" />
              </el-form-item>
              <el-form-item label="密码" prop="password">
                <el-input
                  v-model="loginForm.password"
                  size="large"
                  type="password"
                  show-password
                  placeholder="请输入密码"
                  @keyup.enter="submitLogin"
                />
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
                <el-input v-model="registerForm.username" size="large" placeholder="4-32 位字母/数字/下划线" />
              </el-form-item>
              <el-form-item label="昵称" prop="nickname">
                <el-input v-model="registerForm.nickname" size="large" placeholder="显示在账本里的名字" />
              </el-form-item>
              <el-form-item label="密码" prop="password">
                <el-input
                  v-model="registerForm.password"
                  size="large"
                  type="password"
                  show-password
                  placeholder="6-20 位"
                />
              </el-form-item>
              <el-button type="primary" size="large" class="login-submit" :loading="loading" @click="submitRegister">
                注册并登录
              </el-button>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </div>
    </section>
  </div>
</template>

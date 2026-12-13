<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { AiConfig, UserNotice } from '@/types'
import { authApi, getAiConfig, logout as logoutApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { getRole, setRole } from '@/utils/token'
import { resetClientSession } from '@/utils/session'
import { currentMonth, shiftMonth } from '@/utils/date'
import { isDark, toggleTheme } from '@/utils/theme'
import AiChatDrawer from '@/components/AiChatDrawer.vue'
import RecordFormDialog from '@/components/RecordFormDialog.vue'
import AdminSettingsDialog from '@/components/AdminSettingsDialog.vue'

const store = useLedgerStore()
const route = useRoute()
const router = useRouter()
const aiOpen = computed({
  get: () => store.aiDrawerOpen,
  set: (value: boolean) => {
    store.aiDrawerOpen = value
  },
})
const aiConfig = ref<AiConfig | null>(null)
const aiConfigured = computed(() =>
  Boolean(aiConfig.value?.hasApiKey && aiConfig.value.modelName),
)
const recordOpen = ref(false)
const settingsOpen = ref(false)
const adminSettingsOpen = ref(false)
const refreshing = ref(false)
const isCompact = ref(false)
const unreadNotices = ref<UserNotice[]>([])
const noticePopupOpen = ref(false)
const allNotices = ref<UserNotice[]>([])
const loadingAllNotices = ref(false)

async function loadUnreadNotices(): Promise<void> {
  try {
    const list = await authApi.getUnreadNotices()
    if (list.length > 0) {
      unreadNotices.value = list
      noticePopupOpen.value = true
    }
  } catch {
    // 忽略通知拉取失败，避免阻塞主界面加载
  }
}

async function loadAllNotices(): Promise<void> {
  loadingAllNotices.value = true
  try {
    allNotices.value = await authApi.getAllNotices()
  } catch {
    // 忽略加载异常
  } finally {
    loadingAllNotices.value = false
  }
}

async function removeNotice(id: number): Promise<void> {
  try {
    await authApi.deleteNotice(id)
    allNotices.value = allNotices.value.filter((item) => item.id !== id)
    unreadNotices.value = unreadNotices.value.filter((item) => item.id !== id)
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

async function confirmNotices(): Promise<void> {
  noticePopupOpen.value = false
  try {
    await authApi.ackNotices()
    unreadNotices.value = []
  } catch {
    // 忽略确认异常
  }
}

let compactQuery: MediaQueryList | null = null

function syncCompact(): void {
  isCompact.value = compactQuery?.matches ?? false
}

async function loadAiConfig(): Promise<void> {
  try {
    aiConfig.value = await getAiConfig()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

watch(aiOpen, (open) => {
  if (open && !isAdmin.value) void loadAiConfig()
})

async function bootstrapShell(): Promise<void> {
  void loadUnreadNotices()
  if (getRole() === 1 || route.name === 'admin') {
    try {
      const user = await authApi.getMe()
      store.me = user
      setRole(user.role)
      if (user.role !== 1) {
        void store.bootstrap().catch(() => undefined)
        void loadAiConfig()
      }
    } catch {
      // 错误提示与鉴权跳转由全局响应拦截器统一处理
    }
    return
  }
  void store.bootstrap().catch(() => undefined)
  void loadAiConfig()
}

function handleGlobalKeydown(event: KeyboardEvent): void {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    if (isAdmin.value || isAdminConsole.value) return
    event.preventDefault()
    aiOpen.value = !aiOpen.value
    return
  }
  if (event.key === 'Escape' && aiOpen.value) {
    aiOpen.value = false
  }
}

onMounted(() => {
  void bootstrapShell()
  compactQuery = window.matchMedia('(max-width: 720px)')
  syncCompact()
  compactQuery.addEventListener('change', syncCompact)
  window.addEventListener('keydown', handleGlobalKeydown)
})

onBeforeUnmount(() => {
  compactQuery?.removeEventListener('change', syncCompact)
  window.removeEventListener('keydown', handleGlobalKeydown)
})

const monthModel = computed({
  get: () => store.month,
  set: (value: string) => selectMonth(value),
})

const isCurrentMonth = computed(() => store.month === currentMonth())

function selectMonth(value: string): void {
  if (!value) return
  store.filters.date = undefined
  store.filters.range = undefined
  if (route.name === 'records') {
    const query: Record<string, string> = { month: value }
    if (store.filters.categoryId !== undefined) {
      query.categoryId = String(store.filters.categoryId)
    }
    const keyword = store.filters.keyword.trim()
    if (keyword) query.keyword = keyword
    void router.replace({ name: 'records', query }).catch(() => undefined)
    return
  }
  void store.setMonth(value).catch(() => undefined)
}

function shiftGlobalMonth(delta: number): void {
  selectMonth(shiftMonth(store.month, delta))
}

const nickname = computed(() => store.me?.nickname ?? '同学')
const streakDays = computed(() => store.achievements?.streakDays ?? store.me?.streakDays ?? 0)
const isAdmin = computed(() => store.me?.role === 1 || getRole() === 1)
const isAdminConsole = computed(() => route.name === 'admin')
const showMonthSwitcher = computed(
  () =>
    !isAdminConsole.value &&
    !['profile', 'ai-config', 'assistant'].includes(String(route.name)),
)

watch(
  () => store.me?.role,
  (role) => {
    if (role === 1 && route.name !== 'admin') {
      void router.replace({ name: 'admin' }).catch(() => undefined)
    }
  },
  { immediate: true },
)
const sectionTitle = computed(() => (route.meta.title as string | undefined) ?? '复盘看板')
const dockTipPlacement = computed(() => (isCompact.value ? 'top' : 'right'))
const settingsActive = computed(
  () =>
    settingsOpen.value ||
    ['templates', 'ai-config', 'budget', 'profile', 'diagnosis'].includes(String(route.name)),
)

/** 全局时间回到今天：把共用月份切回当前月并清空账单页的日期/范围筛选 */
function goToday(): void {
  const targetMonth = currentMonth()
  if (route.name === 'records') {
    const query: Record<string, string> = {}
    if (targetMonth !== store.month) query.month = targetMonth
    void router.replace({ name: 'records', query }).catch(() => undefined)
    return
  }
  store.filters.date = undefined
  store.filters.range = undefined
  if (targetMonth !== store.month) {
    void store.setMonth(targetMonth).catch(() => undefined)
  }
}

async function refresh(): Promise<void> {
  refreshing.value = true
  try {
    await store.refreshAll()
    ElMessage.success('数据已刷新')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    refreshing.value = false
  }
}

/** 进入账单流水：沿用左上角共用时间，不强制跳回今天 */
function goRecords(): void {
  if (route.name === 'records') return
  void router
    .push({ name: 'records', query: { month: store.month } })
    .catch(() => undefined)
}

function goDashboard(): void {
  void router.push({ name: 'dashboard' })
}

function goHome(): void {
  if (isAdmin.value) {
    goAdmin()
    return
  }
  goDashboard()
}

function goAdmin(): void {
  if (route.name === 'admin') return
  void router.push({ name: 'admin' }).catch(() => undefined)
}

async function onUserCommand(command: string): Promise<void> {
  if (command !== 'logout') return
  await logoutApi().catch(() => undefined)
  resetClientSession()
  ElMessage.success('已退出登录')
  void router.push({ name: 'login' })
}

function goTemplates(): void {
  settingsOpen.value = false
  void router.push({ name: 'templates' })
}

function openBudget(): void {
  settingsOpen.value = false
  void router.push({ name: 'budget' })
}

function openAccount(): void {
  settingsOpen.value = false
  void router.push({ name: 'profile' })
}

function openDiagnosis(): void {
  settingsOpen.value = false
  void router.push({ name: 'diagnosis' })
}

function openAiConfig(): void {
  settingsOpen.value = false
  aiOpen.value = false
  void router.push({ name: 'ai-config' })
}
</script>

<template>
  <div class="app-layout" :class="{ 'is-assistant-route': route.name === 'assistant' }">
    <nav class="dock" aria-label="主导航">
      <template v-if="!isAdmin">
      <el-tooltip content="账单流水" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': route.name === 'records' }"
          aria-label="账单流水"
          @click="goRecords"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.9"
            stroke-linecap="round"
          >
            <path d="M4 6h16M4 12h16M4 18h10" />
          </svg>
        </button>
      </el-tooltip>

      <el-tooltip content="小金库" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': route.name === 'vault' }"
          aria-label="小金库"
          @click="router.push({ name: 'vault' })"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.9"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <rect x="3.5" y="6.5" width="17" height="12" rx="2.5" />
            <path d="M3.5 10.5h17M16 15h1.5" />
          </svg>
        </button>
      </el-tooltip>

      <el-tooltip content="复盘统计" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': route.name === 'dashboard' }"
          aria-label="复盘统计"
          @click="goDashboard"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.9"
            stroke-linecap="round"
          >
            <path d="M5 20V10M12 20V4M19 20v-7" />
          </svg>
        </button>
      </el-tooltip>

      <el-tooltip content="AI 助手" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': route.name === 'assistant' }"
          aria-label="AI 助手"
          @click="router.push({ name: 'assistant' })"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.9"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
          </svg>
        </button>
      </el-tooltip>

      <el-tooltip content="设置与更多" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': settingsActive }"
          aria-label="设置与更多"
          @click="settingsOpen = true"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9">
            <circle cx="5" cy="12" r="1.4" fill="currentColor" />
            <circle cx="12" cy="12" r="1.4" fill="currentColor" />
            <circle cx="19" cy="12" r="1.4" fill="currentColor" />
          </svg>
        </button>
      </el-tooltip>
      </template>
      <el-tooltip v-if="isAdmin" content="管理中台" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          :class="{ 'is-active': route.name === 'admin' }"
          aria-label="管理中台"
          @click="goAdmin"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 3.2 19 6v5.4c0 4.3-2.8 7.6-7 9.4-4.2-1.8-7-5.1-7-9.4V6l7-2.8Z" />
            <path d="m9.2 12 1.9 1.9 3.7-3.8" />
          </svg>
        </button>
      </el-tooltip>
      <el-tooltip v-if="isAdmin" content="管理员设置" :placement="dockTipPlacement" :show-after="200">
        <button
          type="button"
          class="dock-btn"
          aria-label="管理员设置"
          @click="adminSettingsOpen = true"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M4 7h9M18 7h2M4 17h2M10 17h10" />
            <circle cx="15.5" cy="7" r="2.2" />
            <circle cx="8" cy="17" r="2.2" />
          </svg>
        </button>
      </el-tooltip>
    </nav>

    <div v-if="!isAdmin" class="fab-stack">
      <el-tooltip content="AI 财务管家" placement="left" :show-after="200">
        <button
          type="button"
          class="fab-ai"
          aria-label="AI 财务管家"
          @click="aiOpen = true"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
            <path d="M18.5 15.5 19.2 18l2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.5Z" />
          </svg>
        </button>
      </el-tooltip>

      <el-tooltip content="手动记一笔" placement="left" :show-after="200">
        <button
          type="button"
          class="fab-add"
          aria-label="手动记一笔"
          @click="recordOpen = true"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2.2"
            stroke-linecap="round"
          >
            <path d="M12 5v14M5 12h14" />
          </svg>
        </button>
      </el-tooltip>
    </div>

    <div class="app-main">
      <header class="topbar">
        <div class="topbar-inner">
          <div class="topbar-left">
            <button
              type="button"
              class="topbar-brand"
              aria-label="返回 CountDiary 首页"
              @click="goHome"
            >
              <img class="topbar-brand-logo" src="/favicon.svg?v=3" alt="" width="26" height="26" />
              <span class="topbar-brand-text">CountDiary</span>
            </button>
            <span class="topbar-context">{{ sectionTitle }}</span>
          </div>

          <div v-if="showMonthSwitcher" class="topbar-center">
            <div class="month-switcher" role="group" aria-label="月份切换">
              <el-tooltip content="上一个月" placement="bottom" :show-after="200">
                <button
                  type="button"
                  class="month-shift-btn"
                  aria-label="上一个月"
                  @click="shiftGlobalMonth(-1)"
                >
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.9"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M14.5 7 9.5 12l5 5" />
                  </svg>
                </button>
              </el-tooltip>
              <el-date-picker
                v-model="monthModel"
                type="month"
                value-format="YYYY-MM"
                :format="isCompact ? 'YYYY-MM' : 'YYYY 年 MM 月'"
                :clearable="false"
                class="month-picker"
              />
              <el-tooltip content="下一个月" placement="bottom" :show-after="200">
                <button
                  type="button"
                  class="month-shift-btn"
                  aria-label="下一个月"
                  @click="shiftGlobalMonth(1)"
                >
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.9"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M9.5 7l5 5-5 5" />
                  </svg>
                </button>
              </el-tooltip>
            </div>
          </div>

          <div class="topbar-right">
            <el-button
              v-if="showMonthSwitcher"
              class="ghost-action today-action"
              :class="{ 'is-highlighted': !isCurrentMonth }"
              @click="goToday"
            >
              今天
            </el-button>
            <el-button
              v-if="!isAdminConsole"
              class="ghost-action refresh-action"
              aria-label="刷新"
              :loading="refreshing"
              @click="refresh"
            >
              <svg
                v-if="!refreshing"
                class="refresh-icon"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.9"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path d="M21 12a9 9 0 1 1-2.64-6.36" />
                <path d="M21 3v6h-6" />
              </svg>
              <span class="refresh-label">刷新</span>
            </el-button>
            <el-button v-if="!isAdminConsole" class="diagnosis-action" @click="openDiagnosis">
              <svg
                class="diagnosis-sparkle"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
              </svg>
              月度诊断
            </el-button>
            <el-tooltip
              v-if="!isAdmin && !isAdminConsole && streakDays > 0"
              :content="`已连续记账 ${streakDays} 天，点击查看成就`"
              placement="bottom"
              :show-after="200"
            >
              <button
                type="button"
                class="streak-chip"
                :aria-label="`已连续记账 ${streakDays} 天，点击查看成就`"
                @click="openAccount"
              >
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M12 3c1.8 3.2 4.8 4.6 4.8 8.2A4.8 4.8 0 0 1 12 16a4.8 4.8 0 0 1-4.8-4.8C7.2 8.7 9.3 6.9 12 3Z" />
                  <path d="M12 21c2.2 0 4-1.5 4-3.5S14.8 14 12 14s-4 1.5-4 3.5S9.8 21 12 21Z" />
                </svg>
                <span>连续 {{ streakDays }} 天</span>
              </button>
            </el-tooltip>
            <el-popover
              placement="bottom-end"
              :width="330"
              trigger="click"
              :teleported="false"
              popper-class="notice-history-popper"
              @show="loadAllNotices"
            >
              <template #reference>
                <button
                  type="button"
                  class="theme-toggle-btn notice-bell-btn"
                  aria-label="历史通知"
                >
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.8"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
                    <path d="M13.73 21a2 2 0 0 1-3.46 0" />
                  </svg>
                  <span v-if="unreadNotices.length > 0" class="notice-bell-dot" />
                </button>
              </template>

              <div class="nh-panel">
                <div class="nh-head">
                  <strong>历史通知</strong>
                  <span v-if="allNotices.length > 0" class="nh-count">{{ allNotices.length }} 条</span>
                </div>
                <div v-loading="loadingAllNotices" class="nh-body">
                  <p v-if="!loadingAllNotices && allNotices.length === 0" class="nh-empty">
                    暂无历史通知
                  </p>
                  <ul v-else class="nh-list">
                    <li v-for="item in allNotices" :key="item.id" class="nh-item">
                      <div class="nh-copy">
                        <p class="nh-text">{{ item.content }}</p>
                        <span class="nh-time">{{ item.createdAt }}</span>
                      </div>
                      <button
                        type="button"
                        class="nh-del"
                        aria-label="删除通知"
                        @click="removeNotice(item.id)"
                      >
                        ×
                      </button>
                    </li>
                  </ul>
                </div>
              </div>
            </el-popover>

            <el-tooltip
              :content="isDark ? '切换至浅色模式' : '切换至深色模式'"
              placement="bottom"
              :show-after="200"
            >
              <button
                type="button"
                class="theme-toggle-btn"
                :aria-label="isDark ? '切换至浅色模式' : '切换至深色模式'"
                @click="toggleTheme()"
              >
                <svg
                  v-if="isDark"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <circle cx="12" cy="12" r="4" />
                  <path d="M12 2v2M12 20v2m-7.07-15.07 1.41 1.41m11.32 11.32 1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32 1.41-1.41" />
                </svg>
                <svg
                  v-else
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79Z" />
                </svg>
              </button>
            </el-tooltip>
            <el-dropdown @command="onUserCommand">
              <span class="user-chip">
                <span class="user-avatar">{{ nickname.slice(0, 1) }}</span>
                <span class="user-name">{{ nickname }}</span>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="logout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
      </header>

      <div v-loading="store.loading" class="app-content">
        <RouterView v-slot="{ Component }">
          <transition name="page-shift" mode="out-in">
            <component :is="Component" />
          </transition>
        </RouterView>
      </div>
    </div>

    <el-dialog
      v-model="settingsOpen"
      title="设置"
      width="min(540px, 94vw)"
      class="settings-dialog"
    >
      <div class="settings-list">
        <button type="button" class="settings-item is-ai" @click="openAiConfig">
          <span class="settings-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
              <path d="M18.5 15.5 19.2 18l2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.5Z" />
            </svg>
          </span>
          <span class="settings-copy">
            <strong>AI 模型配置</strong>
            <em>配置 API 地址、密钥与当前生效模型</em>
          </span>
          <span class="settings-arrow" aria-hidden="true">›</span>
        </button>

        <button type="button" class="settings-item" @click="goTemplates">
          <span class="settings-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M4 9a8 8 0 0 1 13.7-5.6L20 5.5" />
              <path d="M20 15a8 8 0 0 1-13.7 5.6L4 18.5" />
              <path d="M20 3.5v4h-4M4 20.5v-4h4" />
            </svg>
          </span>
          <span class="settings-copy">
            <strong>固定支出模板</strong>
            <em>管理校园网、话费、会员等周期账单</em>
          </span>
          <span class="settings-arrow" aria-hidden="true">›</span>
        </button>

        <button type="button" class="settings-item" @click="openDiagnosis">
          <span class="settings-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M6 3.5h8l4 4v13H6z" />
              <path d="M14 3.5v4h4M9 12h6M9 15.5h4" />
            </svg>
          </span>
          <span class="settings-copy">
            <strong>月度诊断报告</strong>
            <em>AI 复盘本月消费结构、预算执行与零消费天数</em>
          </span>
          <span class="settings-arrow" aria-hidden="true">›</span>
        </button>

        <button type="button" class="settings-item" @click="openBudget">
          <span class="settings-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <rect x="3.5" y="6.5" width="17" height="12" rx="2.5" />
              <path d="M3.5 10.5h17M16 15h1.5" />
            </svg>
          </span>
          <span class="settings-copy">
            <strong>本月生活费额度</strong>
            <em>调整每月生活费预算与日均可用额度</em>
          </span>
          <span class="settings-arrow" aria-hidden="true">›</span>
        </button>

        <button type="button" class="settings-item" @click="openAccount">
          <span class="settings-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <circle cx="12" cy="8" r="3.5" />
              <path d="M5 20a7 7 0 0 1 14 0" />
            </svg>
          </span>
          <span class="settings-copy">
            <strong>账号与修改密码</strong>
            <em>查看账号信息并更新登录密码</em>
          </span>
          <span class="settings-arrow" aria-hidden="true">›</span>
        </button>
      </div>
    </el-dialog>

    <RecordFormDialog v-model="recordOpen" />
    <AdminSettingsDialog v-model="adminSettingsOpen" />
    <AiChatDrawer
      v-model="aiOpen"
      :model-name="aiConfig?.modelName"
      :configured="aiConfigured"
      :using-default="Boolean(aiConfig?.usingDefault)"
      @open-config="openAiConfig"
    />

    <el-dialog
      v-model="noticePopupOpen"
      width="min(410px, 92vw)"
      :show-close="false"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      align-center
      class="user-notice-dialog"
    >
      <div class="und-body">
        <div class="und-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
            <path d="M13.73 21a2 2 0 0 1-3.46 0" />
          </svg>
        </div>
        <h3 class="und-title">管理员通知</h3>
        <div class="und-list">
          <p v-for="notice in unreadNotices" :key="notice.id" class="und-item">
            {{ notice.content }}
          </p>
        </div>
        <button type="button" class="und-btn" @click="confirmNotices">
          我知道了
        </button>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.streak-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--butter-line);
  border-radius: 999px;
  background: var(--butter-soft);
  color: var(--ink);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease, transform 0.16s ease;
}

.streak-chip:hover,
.streak-chip:focus-visible {
  border-color: var(--butter-ink);
  background: var(--butter);
  transform: translateY(-1px);
  outline: none;
}

.theme-toggle-btn {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--ink-soft);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease, color 0.16s ease, transform 0.16s ease;
}

.theme-toggle-btn:hover,
.theme-toggle-btn:focus-visible {
  border-color: var(--brand-line);
  background: var(--surface-soft);
  color: var(--ink);
  transform: translateY(-1px);
  outline: none;
}

.theme-toggle-btn svg {
  width: 16px;
  height: 16px;
}

.streak-chip svg {
  width: 15px;
  height: 15px;
  color: var(--butter-ink);
}

.page-shift-enter-active,
.page-shift-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.page-shift-enter-from {
  opacity: 0;
  transform: translateY(6px);
}

.page-shift-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

@media (max-width: 1200px) {
  .streak-chip {
    padding: 0 9px;
  }

  .streak-chip span {
    display: none;
  }
}

@media (max-width: 720px) {
  .streak-chip {
    display: none;
  }
}

:deep(.user-notice-dialog) {
  border-radius: 16px;
  border: 1px solid var(--line);
  box-shadow: var(--shadow-pop);
  overflow: hidden;
}

:deep(.user-notice-dialog .el-dialog__header) {
  display: none;
}

:deep(.user-notice-dialog .el-dialog__body) {
  padding: 26px 24px 22px;
}

.und-body {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.und-icon {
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

.und-icon svg {
  width: 22px;
  height: 22px;
}

.und-title {
  margin: 0 0 10px;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 600;
  color: var(--ink);
}

.und-list {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 20px;
  max-height: 240px;
  overflow-y: auto;
}

.und-item {
  margin: 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--ink-soft);
  white-space: pre-wrap;
  word-break: break-word;
}

.und-btn {
  width: 100%;
  height: 40px;
  border-radius: 10px;
  background: var(--btn-primary-bg);
  border: 1px solid var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  outline: none;
  transition: background-color 0.16s ease;
}

.und-btn:hover {
  background: var(--btn-primary-hover);
}

.notice-bell-btn {
  position: relative;
}

.notice-bell-dot {
  position: absolute;
  top: 7px;
  right: 7px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--danger);
}

.nh-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.nh-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--line-soft);
}

.nh-head strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.nh-count {
  font-size: 11.5px;
  color: var(--muted);
}

.nh-body {
  max-height: 280px;
  overflow-y: auto;
}

.nh-empty {
  margin: 0;
  padding: 20px 0;
  text-align: center;
  font-size: 12.5px;
  color: var(--muted);
}

.nh-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.nh-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 10px;
  background: var(--surface-soft);
  border: 1px solid var(--line-soft);
}

.nh-copy {
  flex: 1;
  min-width: 0;
}

.nh-text {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.55;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.nh-time {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: var(--muted-soft);
}

.nh-del {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--danger);
  font-size: 16px;
  font-weight: 600;
  line-height: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.nh-del:hover {
  background: var(--danger-soft);
  color: var(--danger);
}
</style>

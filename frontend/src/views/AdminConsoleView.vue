<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { adminApi } from '@/api'
import type {
  AdminBudgetStatus,
  AdminCategoryShare,
  AdminOverview,
  AdminSortField,
  AdminUser,
  UserRole,
} from '@/types'
import CategorySticker from '@/components/CategorySticker.vue'
import AdminDefaultAiDialog from '@/components/AdminDefaultAiDialog.vue'
import AdminCategoryPanel from '@/components/AdminCategoryPanel.vue'
import { adminPrefs, loadAdminPrefs } from '@/utils/adminPrefs'

loadAdminPrefs()

const overview = ref<AdminOverview | null>(null)
const users = ref<AdminUser[]>([])
const total = ref(0)
const page = ref(1)
const size = ref<number>(adminPrefs.pageSize)
const loadingOverview = ref(false)
const loadingUsers = ref(false)
const refreshing = ref(false)
const statusBusyId = ref<number | null>(null)
const defaultAiOpen = ref(false)
const defaultAiEnabled = ref(false)
const defaultAiModel = ref('')
const activePanel = ref<'users' | 'categories'>('users')
let usersSeq = 0

const filters = reactive({
  keyword: '',
  status: 'ALL' as 'ALL' | '0' | '1',
  hasAi: 'ALL' as 'ALL' | 'true' | 'false',
  sortBy: adminPrefs.sortBy as AdminSortField,
  sortOrder: adminPrefs.sortOrder as 'asc' | 'desc',
})

const statusOptions: Array<{ value: 'ALL' | '0' | '1'; label: string }> = [
  { value: 'ALL', label: '全部' },
  { value: '1', label: '正常' },
  { value: '0', label: '禁用' },
]

const aiOptions: Array<{ value: 'ALL' | 'true' | 'false'; label: string }> = [
  { value: 'ALL', label: '全部' },
  { value: 'true', label: '已接入 AI' },
  { value: 'false', label: '未接入' },
]

const sortOptions: Array<{ value: AdminSortField; label: string }> = [
  { value: 'lastActiveAt', label: '最近活跃' },
  { value: 'activeDays', label: '累计活跃' },
  { value: 'streakDays', label: '连续记账' },
]

const BUDGET_LABELS: Record<AdminBudgetStatus, string> = {
  NORMAL: '额度正常',
  OVER: '已超支',
  UNSET: '未设定',
}

const countFormatter = new Intl.NumberFormat('zh-CN')

const totalUsers = computed(() => overview.value?.totalUsers ?? 0)
const todayActiveUsers = computed(() => overview.value?.todayActiveUsers ?? 0)
const totalRecords = computed(() => overview.value?.totalRecords ?? 0)
const aiAdoptedUsers = computed(() => overview.value?.aiAdoptedUsers ?? 0)
const aiRate = computed(() =>
  totalUsers.value > 0 ? (aiAdoptedUsers.value / totalUsers.value) * 100 : 0,
)
const aiRateText = computed(() => `${aiRate.value.toFixed(1)}%`)
const todayActiveRateText = computed(() =>
  totalUsers.value > 0 ? `${((todayActiveUsers.value / totalUsers.value) * 100).toFixed(1)}%` : '0.0%',
)
const avgRecordsPerUser = computed(() =>
  totalUsers.value > 0 ? (totalRecords.value / totalUsers.value).toFixed(1) : '0.0',
)
const shares = computed<AdminCategoryShare[]>(() => overview.value?.categoryShares ?? [])
const totalStructureRecords = computed(() =>
  shares.value.reduce((sum, item) => sum + (item.recordCount ?? 0), 0),
)
const hoveredShareIndex = ref<number | null>(null)

const DONUT_RADIUS = 72
const DONUT_LENGTH = 2 * Math.PI * DONUT_RADIUS
const DONUT_GAP = 2.8
const DONUT_PALETTE = [
  '#356891',
  '#d47a55',
  '#e5b94e',
  '#588c79',
  '#9b6b83',
  '#969066',
  '#4e7ca1',
  '#b4533c',
]

function shareColor(index: number): string {
  return DONUT_PALETTE[index % DONUT_PALETTE.length] ?? '#356891'
}

const donutSegments = computed(() => {
  let offset = 0
  const hasMultiple = shares.value.length > 1
  return shares.value.map((item, index) => {
    const share = Math.max(0, Math.min(100, item.percentage))
    const rawLength = (share / 100) * DONUT_LENGTH
    const visibleLength = hasMultiple ? Math.max(2, rawLength - DONUT_GAP) : rawLength
    const segment = {
      index,
      categoryName: item.categoryName,
      percentage: item.percentage,
      recordCount: item.recordCount,
      color: shareColor(index),
      dash: `${visibleLength} ${Math.max(0, DONUT_LENGTH - visibleLength)}`,
      dashoffset: -(offset + (hasMultiple ? DONUT_GAP / 2 : 0)),
    }
    offset += rawLength
    return segment
  })
})

const hoveredShare = computed(() => {
  if (hoveredShareIndex.value === null) return null
  return donutSegments.value[hoveredShareIndex.value] ?? null
})

const dialogOpen = ref(false)
const editingUser = ref<AdminUser | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()

interface UserForm {
  username: string
  password: string
  nickname: string
  role: UserRole
}

const form = reactive<UserForm>({
  username: '',
  password: '',
  nickname: '',
  role: 0,
})

const formRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{4,32}$/, message: '4-32 位字母、数字或下划线', trigger: 'blur' },
  ],
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) callback(new Error('昵称不能为空白字符'))
        else if (trimmed.length > 32) callback(new Error('昵称最多 32 个字符'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度需为 6-20 位', trigger: 'blur' },
  ],
}

function formatInt(value: number | null | undefined): string {
  return countFormatter.format(value ?? 0)
}

function initial(name: string): string {
  return (name || '?').slice(0, 1).toUpperCase()
}

function budgetLabel(status: AdminBudgetStatus): string {
  return BUDGET_LABELS[status] ?? '未设定'
}

function isCancel(error: unknown): boolean {
  return error === 'cancel' || error === 'close'
}

async function loadOverview(): Promise<void> {
  loadingOverview.value = true
  try {
    overview.value = await adminApi.getOverview()
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    loadingOverview.value = false
  }
}

async function loadUsers(): Promise<void> {
  const seq = ++usersSeq
  loadingUsers.value = true
  try {
    const status = filters.status === 'ALL' ? undefined : (Number(filters.status) as 0 | 1)
    const hasAi = filters.hasAi === 'ALL' ? undefined : filters.hasAi === 'true'
    const result = await adminApi.listUsers({
      page: page.value,
      size: size.value,
      keyword: filters.keyword.trim() || undefined,
      status,
      hasAi,
      sortBy: filters.sortBy,
      sortOrder: filters.sortOrder,
    })
    if (seq !== usersSeq) return
    users.value = result.list
    total.value = result.total
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    if (seq === usersSeq) {
      loadingUsers.value = false
    }
  }
}

async function loadDefaultAiStatus(): Promise<void> {
  try {
    const config = await adminApi.getDefaultAiConfig()
    defaultAiEnabled.value = config.enabled && config.hasApiKey
    defaultAiModel.value = config.modelName
  } catch {
    // 顶部状态仅作辅助展示
  }
}

async function refreshAll(): Promise<void> {
  refreshing.value = true
  try {
    await Promise.all([loadOverview(), loadUsers(), loadDefaultAiStatus()])
  } finally {
    refreshing.value = false
  }
}

function search(): void {
  page.value = 1
  void loadUsers()
}

function setStatusFilter(value: 'ALL' | '0' | '1'): void {
  filters.status = value
  search()
}

function setAiFilter(value: 'ALL' | 'true' | 'false'): void {
  filters.hasAi = value
  search()
}

function toggleSortOrder(): void {
  filters.sortOrder = filters.sortOrder === 'desc' ? 'asc' : 'desc'
  search()
}

function onPageChange(value: number): void {
  page.value = value
  void loadUsers()
}

function onSizeChange(value: number): void {
  size.value = value
  page.value = 1
  void loadUsers()
}

function openCreate(): void {
  editingUser.value = null
  Object.assign(form, { username: '', password: '', nickname: '', role: 0 })
  dialogOpen.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: unknown): void {
  const user = row as AdminUser
  editingUser.value = user
  Object.assign(form, {
    username: user.username,
    password: '',
    nickname: user.nickname,
    role: user.role,
  })
  dialogOpen.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (editingUser.value) {
      await adminApi.updateUser(editingUser.value.id, {
        nickname: form.nickname.trim(),
        role: form.role,
      })
      ElMessage.success('用户资料已更新')
    } else {
      await adminApi.createUser({
        username: form.username.trim(),
        nickname: form.nickname.trim(),
        role: form.role,
        password: form.password,
      })
      ElMessage.success('用户已创建')
    }
    dialogOpen.value = false
    await Promise.all([loadOverview(), loadUsers()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

async function onStatusChange(
  row: unknown,
  value: string | number | boolean,
): Promise<void> {
  const user = row as AdminUser
  const enabled = value === true || value === 1 || value === '1'
  if (!enabled) {
    try {
      await ElMessageBox.confirm(
        `禁用后「${user.nickname}」将无法登录，已登录的会话也会立即失去账本访问权限。确认禁用？`,
        '禁用账号',
        { confirmButtonText: '确认禁用', cancelButtonText: '取消', type: 'warning' },
      )
    } catch (error) {
      if (isCancel(error)) return
      return
    }
  }

  statusBusyId.value = user.id
  try {
    await adminApi.updateStatus(user.id, enabled ? 1 : 0)
    ElMessage.success(enabled ? '账号已启用' : '账号已禁用')
    await Promise.all([loadOverview(), loadUsers()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    statusBusyId.value = null
  }
}

async function resetPassword(row: unknown): Promise<void> {
  const user = row as AdminUser
  try {
    await ElMessageBox.confirm(
      `确认将「${user.nickname}」的登录密码重置为 123456 吗？`,
      '重置密码',
      { confirmButtonText: '确认重置', cancelButtonText: '取消', type: 'warning' },
    )
  } catch (error) {
    if (isCancel(error)) return
    return
  }

  try {
    await adminApi.resetPassword(user.id)
    await ElMessageBox.alert(
      `「${user.nickname}」的密码已重置为 123456，请通知本人登录后立即修改。`,
      '密码已重置',
      { confirmButtonText: '我知道了', type: 'success' },
    )
  } catch (error) {
    if (isCancel(error)) return
  }
}

async function deleteUser(row: unknown): Promise<void> {
  const user = row as AdminUser
  try {
    await ElMessageBox.confirm(
      `即将删除「${user.nickname}」（@${user.username}）。将同步清除其全部账单、预算、小金库、模板与 AI 配置，且不可恢复。`,
      '删除用户',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'error' },
    )
  } catch (error) {
    if (isCancel(error)) return
    return
  }

  try {
    await adminApi.deleteUser(user.id)
    ElMessage.success('用户及其数据已删除')
    if (users.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await Promise.all([loadOverview(), loadUsers()])
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  }
}

let autoTimer: ReturnType<typeof setInterval> | undefined

function applyAutoRefresh(): void {
  if (autoTimer !== undefined) {
    clearInterval(autoTimer)
    autoTimer = undefined
  }
  const seconds = adminPrefs.autoRefreshSeconds
  if (seconds <= 0) return
  autoTimer = setInterval(() => {
    if (document.visibilityState !== 'visible') return
    void Promise.all([loadOverview(), loadUsers()])
  }, seconds * 1000)
}

watch(
  () => [adminPrefs.pageSize, adminPrefs.sortBy, adminPrefs.sortOrder] as const,
  () => {
    size.value = adminPrefs.pageSize
    filters.sortBy = adminPrefs.sortBy
    filters.sortOrder = adminPrefs.sortOrder
    page.value = 1
    void loadUsers()
  },
)

watch(() => adminPrefs.autoRefreshSeconds, applyAutoRefresh)

const noticeDialogOpen = ref(false)
const noticeTargetUserId = ref<number | null>(null)
const noticeContent = ref('')
const noticeSending = ref(false)
const noticeInputRef = ref<{ focus?: () => void }>()

function openNoticeDialog(row: AdminUser): void {
  noticeTargetUserId.value = row.id
  noticeContent.value = ''
  noticeDialogOpen.value = true
  void nextTick(() => {
    noticeInputRef.value?.focus?.()
  })
}

async function submitNotice(): Promise<void> {
  if (!noticeTargetUserId.value) return
  const text = noticeContent.value.trim()
  if (!text) {
    ElMessage.warning('请输入通知内容')
    return
  }
  noticeSending.value = true
  try {
    await adminApi.sendUserNotice(noticeTargetUserId.value, text)
    ElMessage.success('通知已发送，用户下次登录将收到弹窗提醒')
    noticeDialogOpen.value = false
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    noticeSending.value = false
  }
}

onMounted(() => {
  applyAutoRefresh()
  void refreshAll()
})

onBeforeUnmount(() => {
  if (autoTimer !== undefined) clearInterval(autoTimer)
})
</script>

<template>
  <div class="page admin-page">
    <header class="admin-hero">
      <div class="admin-hero-copy">
        <p class="admin-eyebrow">
          <span class="eyebrow-line" aria-hidden="true"></span>
          ADMIN CONSOLE
        </p>
        <h1>运营管理中台</h1>
      </div>
      <div class="admin-hero-actions">
        <button
          type="button"
          class="admin-ai-trigger"
          :class="{ 'is-enabled': defaultAiEnabled }"
          @click="defaultAiOpen = true"
        >
          <span class="admin-ai-dot" aria-hidden="true"></span>
          <span>
            {{
              defaultAiEnabled
                ? `默认 AI · ${defaultAiModel || '已启用'}`
                : '配置默认 AI'
            }}
          </span>
        </button>
        <div class="privacy-seal">
          <span class="privacy-seal-icon" aria-hidden="true">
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
          </span>
          <span class="privacy-seal-copy">
            <strong>数据脱敏</strong>
          </span>
        </div>
      </div>
    </header>

    <section class="admin-kpi-grid" aria-label="全站宏观指标">
      <article class="admin-kpi is-slate">
        <div class="admin-kpi-head">
          <span class="admin-kpi-label">注册学生数</span>
          <span class="admin-kpi-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <circle cx="9" cy="8" r="3.2" />
              <path d="M3.5 20a5.5 5.5 0 0 1 11 0" />
              <path d="M16 5.2a3.2 3.2 0 0 1 0 6M17.5 14.4A4.6 4.6 0 0 1 21 19" />
            </svg>
          </span>
        </div>
        <p class="admin-kpi-value">{{ formatInt(totalUsers) }}</p>
        <p class="admin-kpi-sub">已接入 AI <strong>{{ formatInt(aiAdoptedUsers) }}</strong> 位学生</p>
      </article>

      <article class="admin-kpi is-butter">
        <div class="admin-kpi-head">
          <span class="admin-kpi-label">今日活跃人数</span>
          <span class="admin-kpi-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M3 12h4l2.2-5 3.8 10 2.3-5H21" />
            </svg>
          </span>
        </div>
        <p class="admin-kpi-value">{{ formatInt(todayActiveUsers) }}</p>
        <p class="admin-kpi-sub">今日活跃占比 <strong>{{ todayActiveRateText }}</strong></p>
      </article>

      <article class="admin-kpi is-clay">
        <div class="admin-kpi-head">
          <span class="admin-kpi-label">全站累计记账笔数</span>
          <span class="admin-kpi-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M6 3.5h12v17l-3-2-3 2-3-2-3 2v-17Z" />
              <path d="M9 8h6M9 12h6M9 16h3" />
            </svg>
          </span>
        </div>
        <p class="admin-kpi-value">{{ formatInt(totalRecords) }}</p>
        <p class="admin-kpi-sub">学生人均约 <strong>{{ avgRecordsPerUser }}</strong> 笔</p>
      </article>

      <article class="admin-kpi is-sage">
        <div class="admin-kpi-head">
          <span class="admin-kpi-label">AI 助手接入率</span>
          <span class="admin-kpi-icon" aria-hidden="true">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M12 3.5 13.6 9l5.4 1.6-5.4 1.6L12 17.6l-1.6-5.4L5 10.6 10.4 9 12 3.5Z" />
              <path d="M18.5 15.5l.7 2.5 2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.5Z" />
            </svg>
          </span>
        </div>
        <p class="admin-kpi-value">{{ aiRateText }}</p>
        <div class="admin-kpi-meter" aria-hidden="true">
          <span :style="{ width: `${Math.min(100, Math.max(0, aiRate))}%` }"></span>
        </div>
      </article>
    </section>

    <section v-loading="loadingOverview" class="card admin-structure">
      <header class="admin-section-head">
        <div class="admin-section-title-group">
          <h2>全站消费结构分布</h2>
          <span v-if="shares.length" class="admin-section-pill">
            {{ shares.length }} 个消费分类 · 共 {{ formatInt(totalStructureRecords) }} 笔
          </span>
        </div>
      </header>

      <div v-if="shares.length" class="admin-structure-body">
        <div class="share-donut-wrap">
          <div class="share-donut">
            <svg viewBox="0 0 200 200" role="img" aria-label="全站消费结构环形图">
              <circle
                cx="100"
                cy="100"
                r="90"
                fill="none"
                stroke="var(--line)"
                stroke-width="1.4"
                stroke-dasharray="2.5 5.5"
              />
              <circle
                cx="100"
                cy="100"
                :r="DONUT_RADIUS"
                fill="none"
                stroke="var(--surface-soft)"
                stroke-width="18"
                transform="rotate(-90 100 100)"
              />
              <circle
                v-for="segment in donutSegments"
                :key="segment.categoryName"
                cx="100"
                cy="100"
                :r="DONUT_RADIUS"
                fill="none"
                :stroke="segment.color"
                :stroke-width="hoveredShareIndex === segment.index ? 22 : 18"
                stroke-linecap="butt"
                :stroke-dasharray="segment.dash"
                :stroke-dashoffset="segment.dashoffset"
                transform="rotate(-90 100 100)"
                class="donut-segment"
                :class="{
                  'is-active': hoveredShareIndex === segment.index,
                  'is-dimmed': hoveredShareIndex !== null && hoveredShareIndex !== segment.index,
                }"
                @mouseenter="hoveredShareIndex = segment.index"
                @mouseleave="hoveredShareIndex = null"
              />
              <circle
                cx="100"
                cy="100"
                r="54"
                fill="none"
                stroke="var(--line)"
                stroke-width="1"
                stroke-dasharray="3 3"
              />
              <circle cx="100" cy="100" r="49" fill="var(--surface-soft)" />
            </svg>
            <div class="share-donut-center">
              <template v-if="hoveredShare">
                <span>{{ hoveredShare.categoryName }}</span>
                <strong class="is-pct" :style="{ color: hoveredShare.color }">
                  {{ hoveredShare.percentage.toFixed(1) }}<small>%</small>
                </strong>
                <em>全站 {{ formatInt(hoveredShare.recordCount) }} 笔</em>
              </template>
              <template v-else>
                <span>全站结构</span>
                <strong>{{ shares.length }}</strong>
                <em>消费分类</em>
              </template>
            </div>
          </div>
        </div>

        <div class="share-grid">
          <article
            v-for="(item, index) in shares"
            :key="item.categoryName"
            class="share-card"
            :class="{ 'is-active': hoveredShareIndex === index }"
            :style="{ '--share-accent': shareColor(index) }"
            @mouseenter="hoveredShareIndex = index"
            @mouseleave="hoveredShareIndex = null"
          >
            <div class="share-card-head">
              <CategorySticker
                :category-name="item.categoryName"
                :icon="item.icon"
                :size="36"
              />
              <span class="share-index">
                <i class="share-dot" :style="{ background: shareColor(index) }" aria-hidden="true"></i>
                {{ String(index + 1).padStart(2, '0') }}
              </span>
            </div>
            <p class="share-name">{{ item.categoryName }}</p>
            <p class="share-value">
              {{ item.percentage.toFixed(1) }}<span>%</span>
            </p>
            <p class="share-meta">全站 {{ formatInt(item.recordCount) }} 笔</p>
            <div class="share-track" aria-hidden="true">
              <span
                :style="{
                  width: `${Math.min(100, Math.max(0, item.percentage))}%`,
                  background: shareColor(index),
                }"
              ></span>
            </div>
          </article>
        </div>
      </div>
      <div v-else class="admin-empty">暂无全站消费数据</div>
    </section>

    <div class="admin-panel-tabs" role="tablist" aria-label="中台管理面板">
      <button
        type="button"
        role="tab"
        :aria-selected="activePanel === 'users'"
        class="admin-panel-tab"
        :class="{ 'is-active': activePanel === 'users' }"
        @click="activePanel = 'users'"
      >
        用户管理中心
      </button>
      <button
        type="button"
        role="tab"
        :aria-selected="activePanel === 'categories'"
        class="admin-panel-tab"
        :class="{ 'is-active': activePanel === 'categories' }"
        @click="activePanel = 'categories'"
      >
        系统分类管理
      </button>
    </div>

    <section v-show="activePanel === 'users'" class="card admin-users">
      <header class="admin-users-head">
        <div class="admin-section-title-group">
          <h2>用户管理中心</h2>
          <span class="admin-section-pill">共 {{ formatInt(total) }} 位账号</span>
        </div>
        <button type="button" class="admin-primary" @click="openCreate">
          <span aria-hidden="true">+</span>
          新增用户
        </button>
      </header>

      <div class="admin-toolbar">
        <el-input
          v-model="filters.keyword"
          class="admin-search"
          placeholder="搜索用户名 / 昵称"
          clearable
          @keyup.enter="search"
          @clear="search"
        >
          <template #prefix>
            <svg
              class="search-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
            >
              <circle cx="11" cy="11" r="6.5" />
              <path d="m16 16 4 4" />
            </svg>
          </template>
        </el-input>

        <div class="pill-group" role="group" aria-label="账号状态筛选">
          <button
            v-for="option in statusOptions"
            :key="option.value"
            type="button"
            class="pill"
            :class="{ 'is-active': filters.status === option.value }"
            @click="setStatusFilter(option.value)"
          >
            {{ option.label }}
          </button>
        </div>

        <div class="pill-group" role="group" aria-label="AI 接入筛选">
          <button
            v-for="option in aiOptions"
            :key="option.value"
            type="button"
            class="pill"
            :class="{ 'is-active': filters.hasAi === option.value }"
            @click="setAiFilter(option.value)"
          >
            {{ option.label }}
          </button>
        </div>

        <div class="admin-sort-group">
          <el-select v-model="filters.sortBy" class="admin-sort" @change="search">
            <el-option
              v-for="option in sortOptions"
              :key="option.value"
              :value="option.value"
              :label="option.label"
            />
          </el-select>
          <el-tooltip :content="filters.sortOrder === 'desc' ? '降序' : '升序'" placement="top">
            <button
              type="button"
              class="sort-direction"
              :class="{ 'is-asc': filters.sortOrder === 'asc' }"
              aria-label="切换排序方向"
              @click="toggleSortOrder"
            >
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M12 5v14M7 14l5 5 5-5" />
              </svg>
            </button>
          </el-tooltip>
        </div>

        <button type="button" class="ghost-refresh" :disabled="refreshing" @click="refreshAll">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
            :class="{ 'is-spinning': refreshing }"
          >
            <path d="M20 11a8 8 0 1 0-2.3 6.4" />
            <path d="M20 4.5V11h-6.5" />
          </svg>
          刷新
        </button>
      </div>

      <div class="table-scroll">
        <el-table
          v-loading="loadingUsers"
          :data="users"
          row-key="id"
          class="admin-table"
          :row-class-name="({ row }: { row: unknown }) => ((row as AdminUser).defaultPassword ? 'is-default-pwd-row' : '')"
          :header-cell-style="{ background: 'transparent' }"
        >
          <el-table-column label="用户信息" min-width="184">
            <template #default="{ row }">
              <div class="user-cell">
                <span class="user-avatar" :class="{ 'is-default-pwd': row.defaultPassword }">{{ initial(row.nickname) }}</span>
                <span class="user-copy">
                  <span class="user-name" :class="{ 'is-default-pwd': row.defaultPassword }">
                    <button
                      type="button"
                      class="user-name-btn"
                      :class="{ 'is-default-pwd': row.defaultPassword }"
                      @click="openNoticeDialog(row as AdminUser)"
                    >
                      {{ row.nickname }}
                    </button>
                    <span class="role-badge" :class="{ 'is-admin': row.role === 1 }">
                      {{ row.role === 1 ? '管理员' : '学生' }}
                    </span>
                    <span v-if="row.defaultPassword" class="default-pwd-badge">
                      默认密码
                    </span>
                  </span>
                  <span class="user-account" :class="{ 'is-default-pwd': row.defaultPassword }">@{{ row.username }}</span>
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="账号状态" width="132">
            <template #default="{ row }">
              <div class="status-cell">
                <el-switch
                  :model-value="row.status === 1"
                  size="small"
                  :loading="statusBusyId === row.id"
                  @change="onStatusChange(row, $event)"
                />
                <span class="status-text" :class="{ 'is-off': row.status === 0 }">
                  {{ row.status === 1 ? '正常' : '已禁用' }}
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="功能接入" width="150">
            <template #default="{ row }">
              <div class="feature-cell">
                <span class="micro-badge" :class="{ 'is-on': row.hasAiConfig }">
                  AI {{ row.hasAiConfig ? '已配置' : '未配置' }}
                </span>
                <span class="micro-badge" :class="{ 'is-on': row.hasVaultGoal }">
                  小金库
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="累计记账" width="94" align="right">
            <template #default="{ row }">
              <span class="record-count">{{ formatInt(row.recordCount) }}<em>笔</em></span>
            </template>
          </el-table-column>

          <el-table-column label="粘性指标" width="146">
            <template #default="{ row }">
              <div class="sticky-cell">
                <span class="streak-badge">
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.8"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 21c3.9 0 6.5-2.4 6.5-6 0-2.8-1.8-5.4-4.2-7.9-.3 2-1.2 3.2-2.3 3.9.2-3.2-1.3-6-3.6-8-1 3.4-2.9 5.2-2.9 8.4 0 5.4 2.7 9.6 6.5 9.6Z" />
                  </svg>
                  连续 {{ row.streakDays }} 天
                </span>
                <span class="active-note">累计活跃 {{ row.activeDays }} 天</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="本月预算" width="104">
            <template #default="{ row }">
              <span class="budget-pill" :class="`is-${String(row.budgetStatus).toLowerCase()}`">
                {{ budgetLabel(row.budgetStatus) }}
              </span>
            </template>
          </el-table-column>

          <el-table-column label="活跃 / 注册时间" min-width="158">
            <template #default="{ row }">
              <div class="time-cell">
                <span>{{ row.lastActiveAt ?? '从未活跃' }}</span>
                <em>注册 {{ String(row.createdAt).slice(0, 10) }}</em>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="170" align="right">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link class="admin-link" @click="openEdit(row)">编辑</el-button>
                <span class="action-divider" aria-hidden="true"></span>
                <el-button link class="admin-link" @click="resetPassword(row)">重置密码</el-button>
                <span class="action-divider" aria-hidden="true"></span>
                <el-button link class="admin-link is-danger" @click="deleteUser(row)">删除</el-button>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <div class="admin-empty">没有符合条件的用户</div>
          </template>
        </el-table>
      </div>

      <footer class="admin-users-foot">
        <span class="admin-users-total">共 {{ formatInt(total) }} 位用户</span>
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </footer>
    </section>

    <AdminCategoryPanel v-if="activePanel === 'categories'" />

    <el-dialog
      v-model="dialogOpen"
      :title="editingUser ? '编辑用户' : '新增用户'"
      width="min(520px, 94vw)"
      class="admin-dialog"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="formRules" label-position="top">
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            :disabled="Boolean(editingUser)"
            placeholder="4-32 位字母、数字或下划线"
          />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" maxlength="32" placeholder="显示在账本里的名字" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-radio-group v-model="form.role" class="role-choice">
            <el-radio-button :value="0">学生用户</el-radio-button>
            <el-radio-button :value="1">管理员</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="!editingUser" label="初始密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="6-20 位初始密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button class="ghost-action" @click="dialogOpen = false">取消</el-button>
        <button type="button" class="admin-primary is-compact" :disabled="submitting" @click="submitForm">
          {{ submitting ? '保存中…' : editingUser ? '保存修改' : '创建用户' }}
        </button>
      </template>
    </el-dialog>

    <AdminDefaultAiDialog v-model="defaultAiOpen" @saved="loadDefaultAiStatus" />

    <el-dialog
      v-model="noticeDialogOpen"
      width="min(400px, 92vw)"
      :show-close="false"
      align-center
      class="minimal-notice-dialog"
    >
      <div class="mnd-body">
        <el-input
          ref="noticeInputRef"
          v-model="noticeContent"
          type="textarea"
          :rows="4"
          :maxlength="500"
          resize="none"
          placeholder="输入通知内容..."
          @keydown.ctrl.enter="submitNotice"
          @keydown.meta.enter="submitNotice"
        />
        <div class="mnd-foot">
          <span class="mnd-count">{{ noticeContent.length }} / 500</span>
          <div class="mnd-actions">
            <button type="button" class="mnd-btn mnd-btn-cancel" @click="noticeDialogOpen = false">
              取消
            </button>
            <button
              type="button"
              class="mnd-btn mnd-btn-send"
              :disabled="noticeSending"
              @click="submitNotice"
            >
              {{ noticeSending ? '发送中...' : '发送' }}
            </button>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-page {
  max-width: 1400px;
  padding-bottom: 48px;
}

.admin-hero {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  margin-bottom: 2px;
}

.admin-eyebrow {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-bottom: 10px;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.18em;
  color: var(--muted);
}

.eyebrow-line {
  width: 28px;
  height: 1.5px;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--brand), transparent);
}

.admin-hero h1 {
  font-family: var(--font-display);
  font-size: 34px;
  font-weight: 600;
  letter-spacing: -0.035em;
  line-height: 1.1;
  color: var(--ink);
}

.admin-hero-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.admin-ai-trigger {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 42px;
  padding: 0 15px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--ink-soft);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px -4px rgba(56, 51, 44, 0.1);
  transition: border-color 0.16s ease, background 0.16s ease, color 0.16s ease, transform 0.16s ease;
}

.admin-ai-trigger:hover {
  border-color: var(--brand-line);
  color: var(--brand-dark);
  background: var(--brand-soft);
  transform: translateY(-1px);
}

.admin-ai-trigger.is-enabled {
  border-color: var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.admin-ai-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--muted-soft);
}

.admin-ai-trigger.is-enabled .admin-ai-dot {
  background: var(--brand);
  box-shadow: 0 0 0 3px rgba(53, 104, 145, 0.16);
}

.privacy-seal {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 42px;
  padding: 0 14px 0 8px;
  border: 1px solid var(--butter-line);
  border-radius: 999px;
  background: var(--butter-soft);
  box-shadow: 0 2px 8px -4px rgba(56, 51, 44, 0.08);
}

.privacy-seal-icon {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--btn-primary-ink);
  background: var(--btn-primary-bg);
}

.privacy-seal-icon svg {
  width: 15px;
  height: 15px;
}

.privacy-seal-copy {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.privacy-seal-copy strong {
  font-size: 12px;
  color: var(--ink);
  letter-spacing: 0.01em;
}

/* ---------- 宏观指标卡 ---------- */

.admin-kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-top: 18px;
}

.admin-kpi {
  --kpi-accent: var(--brand);
  --kpi-soft: var(--brand-soft);
  --kpi-line: var(--brand-line);
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-height: 136px;
  padding: 18px 20px 16px;
  border: 1px solid var(--line);
  border-top: 3px solid var(--kpi-accent);
  border-radius: var(--radius);
  color: var(--ink);
  background: var(--surface);
  box-shadow: var(--shadow-card);
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.admin-kpi:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 22px -12px rgba(56, 51, 44, 0.2);
}

.admin-kpi.is-slate {
  --kpi-accent: var(--brand);
  --kpi-soft: var(--brand-soft);
  --kpi-line: var(--brand-line);
}

.admin-kpi.is-butter {
  --kpi-accent: var(--butter-ink);
  --kpi-soft: var(--butter-soft);
  --kpi-line: var(--butter-line);
}

.admin-kpi.is-clay {
  --kpi-accent: #c9744d;
  --kpi-soft: #fdf0e9;
  --kpi-line: #ecc8b6;
}

.admin-kpi.is-sage {
  --kpi-accent: #4c8572;
  --kpi-soft: #eaf5f0;
  --kpi-line: #bad9cb;
}

:global(html[data-theme='dark']) .admin-kpi.is-clay {
  --kpi-accent: #e09675;
  --kpi-soft: rgba(224, 150, 117, 0.16);
  --kpi-line: rgba(224, 150, 117, 0.34);
}

:global(html[data-theme='dark']) .admin-kpi.is-sage {
  --kpi-accent: #7dbba5;
  --kpi-soft: rgba(125, 187, 165, 0.16);
  --kpi-line: rgba(125, 187, 165, 0.34);
}

.admin-kpi > * {
  position: relative;
  z-index: 1;
}

.admin-kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.admin-kpi-label {
  font-size: 12.5px;
  font-weight: 500;
  letter-spacing: 0.01em;
  color: var(--muted);
}

.admin-kpi-icon {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--kpi-accent);
  background: var(--kpi-soft);
  border: 1px solid var(--kpi-line);
}

.admin-kpi-icon svg {
  width: 17px;
  height: 17px;
}

.admin-kpi-value {
  margin-top: 14px;
  font-family: var(--font-display);
  font-size: 32px;
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1.05;
  color: var(--ink);
  font-variant-numeric: tabular-nums lining-nums;
}

.admin-kpi-sub {
  margin-top: 10px;
  font-size: 11.5px;
  color: var(--muted-soft);
}

.admin-kpi-sub strong {
  font-weight: 600;
  color: var(--ink-soft);
  font-variant-numeric: tabular-nums;
}

.admin-kpi-meter {
  height: 5px;
  margin-top: 14px;
  border-radius: 999px;
  background: var(--line-soft);
  overflow: hidden;
}

.admin-kpi-meter span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--kpi-accent);
  transition: width 0.35s ease;
}

/* ---------- 消费结构 ---------- */

.admin-structure {
  padding: 22px 24px 24px;
  background: var(--surface);
}

.admin-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.admin-section-title-group {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.admin-section-head h2 {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.admin-section-pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface-soft);
  color: var(--muted);
  font-size: 11px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.admin-structure-body {
  display: grid;
  grid-template-columns: minmax(236px, 0.8fr) minmax(0, 2.55fr);
  gap: 26px;
  align-items: center;
}

.share-donut-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 4px;
}

.share-donut {
  position: relative;
  width: min(232px, 100%);
  aspect-ratio: 1;
}

.share-donut svg {
  width: 100%;
  height: 100%;
  display: block;
}

.donut-segment {
  cursor: pointer;
  transition: stroke-width 0.18s ease, opacity 0.18s ease;
}

.donut-segment.is-dimmed {
  opacity: 0.3;
}

.share-donut-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 0 42px;
  text-align: center;
  pointer-events: none;
}

.share-donut-center span {
  font-size: 10.5px;
  font-weight: 500;
  letter-spacing: 0.08em;
  color: var(--muted);
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.share-donut-center strong {
  font-family: var(--font-display);
  font-size: 32px;
  font-weight: 700;
  line-height: 1.05;
  letter-spacing: -0.04em;
  color: var(--ink);
  font-variant-numeric: tabular-nums lining-nums;
}

.share-donut-center strong.is-pct {
  font-size: 24px;
}

.share-donut-center strong small {
  margin-left: 1px;
  font-size: 13px;
  font-weight: 600;
}

.share-donut-center em {
  font-style: normal;
  font-size: 10.5px;
  color: var(--muted-soft);
}

.share-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.share-card {
  min-width: 0;
  padding: 13px 14px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
  cursor: pointer;
  transition: border-color 0.18s ease, background 0.18s ease, transform 0.18s ease, box-shadow 0.18s ease;
}

.share-card:hover,
.share-card.is-active {
  transform: translateY(-2px);
  background: var(--surface);
  border-color: var(--share-accent, var(--brand-line));
  box-shadow: 0 8px 18px -10px rgba(56, 51, 44, 0.22);
}

.share-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.share-index {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: var(--font-display);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--muted-soft);
}

.share-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.share-name {
  margin-top: 11px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink);
}

.share-value {
  margin-top: 4px;
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  line-height: 1.08;
  letter-spacing: -0.03em;
  color: var(--ink);
  font-variant-numeric: tabular-nums lining-nums;
}

.share-value span {
  margin-left: 2px;
  font-size: 12px;
  font-weight: 500;
  color: var(--muted);
}

.share-meta {
  margin-top: 4px;
  font-size: 10.5px;
  color: var(--muted-soft);
}

.share-track {
  height: 4px;
  margin-top: 10px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--line);
}

.share-track span {
  display: block;
  height: 100%;
  border-radius: inherit;
  transition: width 0.3s ease;
}

.admin-empty {
  padding: 42px 0;
  text-align: center;
  font-size: 12.5px;
  color: var(--muted);
}

/* ---------- 用户管理 ---------- */

.admin-panel-tabs {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  margin-top: 4px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface-soft);
}

.admin-panel-tab {
  padding: 8px 18px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}

.admin-panel-tab:hover {
  color: var(--ink);
}

.admin-panel-tab.is-active {
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  box-shadow: 0 4px 10px -6px rgba(34, 35, 34, 0.35);
}

.admin-users {
  padding: 20px 22px 12px;
  overflow: hidden;
}

.admin-users-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.admin-users-head h2 {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.admin-primary {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  flex-shrink: 0;
  padding: 9px 16px;
  border: 1px solid var(--btn-primary-bg);
  border-radius: 8px;
  color: var(--btn-primary-ink);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.01em;
  cursor: pointer;
  background: var(--btn-primary-bg);
  transition: transform 0.16s ease, background 0.16s ease, box-shadow 0.16s ease;
}

.admin-primary span {
  font-size: 16px;
  line-height: 1;
}

.admin-primary:hover {
  background: var(--btn-primary-hover);
  transform: translateY(-1px);
  box-shadow: 0 6px 14px -6px rgba(9, 9, 11, 0.32);
}

.admin-primary:disabled {
  opacity: 0.6;
  cursor: default;
  transform: none;
}

.admin-primary.is-compact {
  padding: 8px 18px;
  margin-left: 8px;
}

.admin-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin: 16px 0 8px;
  padding: 10px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 14px;
  background: var(--surface-soft);
}

.admin-search {
  width: 238px;
}

.search-icon {
  width: 15px;
  height: 15px;
  color: var(--muted-soft);
}

.pill-group {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 8px;
  border: 1px solid var(--line);
  background: var(--surface);
}

.pill {
  padding: 5px 11px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--muted);
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.4;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease;
}

.pill:hover {
  color: var(--ink);
}

.pill.is-active {
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.admin-sort-group {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.admin-sort {
  width: 118px;
}

.sort-direction {
  width: 32px;
  height: 32px;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--surface);
  color: var(--muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: color 0.18s ease, border-color 0.18s ease, transform 0.18s ease;
}

.sort-direction svg {
  width: 14px;
  height: 14px;
  transition: transform 0.2s ease;
}

.sort-direction.is-asc svg {
  transform: rotate(180deg);
}

.sort-direction:hover {
  color: var(--ink);
  border-color: var(--brand-line);
}

.ghost-refresh {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--surface);
  color: var(--ink-soft);
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: border-color 0.18s ease, color 0.18s ease;
}

.ghost-refresh svg {
  width: 14px;
  height: 14px;
}

.ghost-refresh:hover {
  border-color: var(--brand-line);
  color: var(--brand-dark);
}

.ghost-refresh:disabled {
  opacity: 0.6;
  cursor: default;
}

.is-spinning {
  animation: admin-spin 0.8s linear infinite;
}

@keyframes admin-spin {
  to {
    transform: rotate(360deg);
  }
}

.table-scroll {
  width: 100%;
  overflow-x: hidden;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface);
}

.admin-table {
  width: 100%;
  --el-table-header-bg-color: var(--surface-soft);
  --el-table-bg-color: var(--surface);
  --el-table-tr-bg-color: var(--surface);
  --el-table-border-color: var(--line-soft);
  --el-table-row-hover-bg-color: var(--surface-soft);
  --el-table-header-text-color: var(--muted);
  --el-table-text-color: var(--ink-soft);
}

.admin-table :deep(.el-table__header th.el-table__cell) {
  padding: 11px 0;
  background: var(--surface-soft);
  border-bottom: 1px solid var(--line);
  color: var(--muted);
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.admin-table :deep(.el-table__body td.el-table__cell) {
  padding: 13px 0;
  border-bottom: 1px solid var(--line-soft);
  vertical-align: middle;
}

.admin-table :deep(.el-table__body tr:last-child td.el-table__cell) {
  border-bottom: none;
}

.admin-table :deep(.el-table__body tr:hover > td.el-table__cell) {
  background: var(--surface-soft) !important;
}

.admin-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 0;
  padding-left: 4px;
}

.user-avatar {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--brand);
  background: var(--brand-soft);
  border: 1px solid var(--brand-line);
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 600;
}

.user-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.user-name {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
}

.user-account {
  font-size: 11px;
  color: var(--muted-soft);
}

.role-badge {
  padding: 1px 7px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface-soft);
  color: var(--muted);
  font-size: 9.5px;
  font-weight: 500;
  line-height: 1.6;
}

.role-badge.is-admin {
  border-color: var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.default-pwd-badge {
  padding: 1px 7px;
  border-radius: 999px;
  border: 1px solid rgba(180, 83, 60, 0.28);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 9.5px;
  font-weight: 600;
  line-height: 1.6;
}

.user-avatar.is-default-pwd {
  background: var(--danger-soft);
  border-color: rgba(180, 83, 60, 0.34);
  color: var(--danger);
}

.user-name.is-default-pwd {
  color: var(--ink);
}

.user-account.is-default-pwd {
  color: var(--muted-soft);
}

.user-name-btn {
  padding: 0;
  border: none;
  background: transparent;
  font: inherit;
  color: inherit;
  cursor: pointer;
  text-align: left;
  transition: color 0.15s ease;
}

.user-name-btn:hover {
  color: var(--brand);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.user-name-btn.is-default-pwd:hover {
  color: #b91c1c;
}

:deep(.minimal-notice-dialog) {
  border-radius: 16px;
  border: 1px solid var(--line);
  background: var(--surface);
  box-shadow: var(--shadow-pop);
  overflow: hidden;
}

:deep(.minimal-notice-dialog .el-dialog__header) {
  display: none;
}

:deep(.minimal-notice-dialog .el-dialog__body) {
  padding: 20px;
}

.mnd-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.mnd-body :deep(.el-textarea__inner) {
  padding: 12px 14px;
  border-radius: 12px;
  background-color: var(--surface-soft);
  box-shadow: 0 0 0 1px var(--line) inset;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--ink);
  transition: background-color 0.16s ease, box-shadow 0.16s ease;
}

.mnd-body :deep(.el-textarea__inner::placeholder) {
  color: var(--muted-soft);
}

.mnd-body :deep(.el-textarea__inner:hover) {
  box-shadow: 0 0 0 1px var(--muted-soft) inset;
}

.mnd-body :deep(.el-textarea__inner:focus) {
  background-color: var(--surface);
  box-shadow:
    0 0 0 1px var(--brand) inset,
    0 0 0 3px var(--brand-soft);
}

.mnd-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.mnd-count {
  font-size: 12px;
  color: var(--muted-soft);
  font-variant-numeric: tabular-nums;
}

.mnd-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.mnd-btn {
  height: 36px;
  padding: 0 16px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  outline: none;
  transition: background-color 0.15s ease, border-color 0.15s ease, transform 0.1s ease;
}

.mnd-btn:active {
  transform: scale(0.985);
}

.mnd-btn-cancel {
  background: var(--surface);
  border: 1px solid var(--line);
  color: var(--muted);
}

.mnd-btn-cancel:hover {
  background: var(--surface-soft);
  border-color: var(--muted-soft);
  color: var(--ink);
}

.mnd-btn-send {
  background: var(--btn-primary-bg);
  border: 1px solid var(--btn-primary-bg);
  color: var(--btn-primary-ink);
}

.mnd-btn-send:hover:not(:disabled) {
  background: var(--btn-primary-hover);
  border-color: var(--btn-primary-hover);
}

.mnd-btn-send:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.admin-table :deep(.el-table__body tr.is-default-pwd-row > td.el-table__cell) {
  background: var(--surface);
}

.admin-table :deep(.el-table__body tr.is-default-pwd-row > td.el-table__cell:first-child) {
  box-shadow: inset 3px 0 0 rgba(180, 83, 60, 0.65);
}

.admin-table :deep(.el-table__body tr.is-default-pwd-row:hover > td.el-table__cell) {
  background: var(--surface-soft) !important;
}

.status-cell {
  display: flex;
  align-items: center;
  gap: 9px;
}

.status-text {
  font-size: 11.5px;
  color: var(--success);
}

.status-text.is-off {
  color: var(--danger);
}

.feature-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.micro-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 8px;
  border: 1px solid transparent;
  border-radius: 999px;
  background: var(--surface-soft);
  color: var(--muted-soft);
  font-size: 10px;
  font-weight: 500;
  white-space: nowrap;
}

.micro-badge.is-on {
  border-color: var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.record-count {
  font-family: var(--font-display);
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
  font-variant-numeric: tabular-nums lining-nums;
}

.record-count em {
  margin-left: 3px;
  font-family: var(--font-sans);
  font-size: 10.5px;
  font-style: normal;
  font-weight: 500;
  color: var(--muted-soft);
}

.sticky-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.streak-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border: 1px solid var(--butter-line);
  border-radius: 999px;
  background: var(--butter-soft);
  color: var(--ink);
  font-size: 10.5px;
  font-weight: 600;
  white-space: nowrap;
}

.streak-badge svg {
  width: 12px;
  height: 12px;
  color: var(--butter-ink);
}

.active-note {
  padding-left: 2px;
  font-size: 10.5px;
  color: var(--muted-soft);
  white-space: nowrap;
}

.budget-pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border-radius: 999px;
  border: 1px solid transparent;
  font-size: 10.5px;
  font-weight: 500;
  white-space: nowrap;
}

.budget-pill.is-normal {
  border-color: var(--brand-line);
  background: var(--success-soft);
  color: var(--success);
}

.budget-pill.is-over {
  border-color: rgba(180, 83, 60, 0.34);
  background: var(--danger-soft);
  color: var(--danger);
}

.budget-pill.is-unset {
  border-color: var(--line);
  background: var(--surface-soft);
  color: var(--muted-soft);
}

.time-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 11px;
  color: var(--ink-soft);
  white-space: nowrap;
}

.time-cell em {
  font-style: normal;
  font-size: 10px;
  color: var(--muted-soft);
}

.row-actions {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 7px;
  white-space: nowrap;
}

.row-actions :deep(.el-button) {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
  font-weight: 500;
}

.admin-link {
  color: var(--brand-dark);
}

.admin-link:hover {
  color: var(--brand);
}

.admin-link.is-danger {
  color: var(--danger);
}

.action-divider {
  width: 1px;
  height: 11px;
  background: var(--line);
}

.admin-users-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 12px 2px 4px;
  border-top: 1px solid var(--line-soft);
  margin-top: 2px;
}

.admin-users-total {
  font-size: 11.5px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.role-choice :deep(.el-radio-button__inner) {
  border-color: var(--line);
  background: var(--surface);
  color: var(--ink-soft);
  box-shadow: none;
}

.role-choice :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  border-color: var(--btn-primary-bg);
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  box-shadow: none;
}

@media (max-width: 1180px) {
  .admin-kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .admin-structure-body {
    grid-template-columns: 1fr;
  }

  .share-donut-wrap {
    flex-direction: row;
    justify-content: center;
    gap: 20px;
  }

}

@media (max-width: 900px) {
  .share-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .admin-hero h1 {
    font-size: 26px;
  }

  .admin-kpi-grid {
    grid-template-columns: 1fr;
  }

  .admin-structure {
    padding: 18px 16px;
  }

  .share-donut-wrap {
    flex-direction: column;
  }


  .admin-users {
    padding: 16px 14px 10px;
  }

  .admin-toolbar {
    flex-direction: column;
    align-items: stretch;
  }

  .admin-search {
    width: 100%;
  }

  .admin-sort-group,
  .ghost-refresh {
    justify-content: space-between;
  }

  .admin-sort {
    flex: 1;
    width: auto;
  }
}
</style>

import type {
  AdminBudgetStatus,
  AdminCategoryShare,
  AdminOverview,
  AdminSortField,
  AdminUser,
  UserRole,
} from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, saveDb } from './db'
import type { MockUser } from './db'
import { addDays, currentMonth, formatDateTime, round2, todayStr } from './date'
import { getBudgetOverview } from './stats'
import { listGoals } from './vault'
import { createMockToken } from './token'

function userInfo(user: MockUser): Record<string, unknown> {
  return {
    id: user.id,
    username: user.username,
    nickname: user.nickname,
    role: user.role ?? 0,
    status: user.status ?? 1,
    activeDays: user.activeDays ?? 0,
    streakDays: user.streakDays ?? 0,
    lastActiveAt: user.lastActiveAt ?? null,
    createdAt: user.createdAt,
  }
}

/** 与后端 UserActivityService 保持一致：同一自然日只记一次活跃 */
export function touchUserActivity(userId: number): void {
  const user = getDb().users.find((item) => item.id === userId)
  if (!user) return
  const today = todayStr()
  const lastDate = user.lastActiveAt?.slice(0, 10)
  const activeDays = user.activeDays ?? 0
  let streakDays = user.streakDays ?? 0

  if (!lastDate) {
    user.activeDays = activeDays + 1
    user.streakDays = 1
  } else if (lastDate < today) {
    user.activeDays = activeDays + 1
    user.streakDays = lastDate === addDays(today, -1) ? streakDays + 1 : 1
  } else if (streakDays <= 0) {
    user.streakDays = 1
  }
  user.lastActiveAt = formatDateTime(new Date())
  saveDb()
}

export function achievements(request: MockRequest): MockResponse {
  const db = getDb()
  const user = db.users.find((item) => item.id === request.userId)
  if (!user) return failure('用户不存在', 401)

  const totalRecords = db.records.filter(
    (record) => record.userId === user.id && record.type === 1 && record.deleted !== 1,
  ).length
  const goals = listGoals(user.id)
  let balance = 0
  let goal = 0
  let anyGoalCompleted = false
  for (const item of goals) {
    balance += item.balance
    goal += item.targetAmount
    if (item.targetAmount > 0 && item.balance >= item.targetAmount) anyGoalCompleted = true
  }
  balance = round2(balance)
  goal = round2(goal > 0 ? goal : 1000)
  const activeDays = user.activeDays ?? 0
  const streakDays = user.streakDays ?? 0

  return success({
    activeDays,
    streakDays,
    lastActiveAt: user.lastActiveAt ?? null,
    totalRecords,
    badges: [
      badge('FIRST_CHECKIN', '初次打卡', '首次登录或记账即解锁', 'spark', activeDays, 1, '天'),
      badge('STREAK_7', '七日同行', '连续记账满 7 天', 'flame', streakDays, 7, '天'),
      badge('STREAK_30', '月度坚持', '连续记账满 30 天', 'calendar-check', streakDays, 30, '天'),
      badge('RECORDS_100', '百笔记录', '累计记账满 100 笔', 'notebook', totalRecords, 100, '笔'),
      badge('VAULT_GOAL', '心愿达成', '任一目标余额首次达到其目标金额', 'vault', balance, goal, '元', anyGoalCompleted),
    ],
  })
}

function badge(
  code: string,
  name: string,
  description: string,
  icon: string,
  progress: number,
  target: number,
  unit: string,
  unlocked = progress >= target,
): Record<string, unknown> {
  return {
    code,
    name,
    description,
    icon,
    unlocked,
    progress: round2(progress),
    target: round2(target),
    unit,
  }
}

export function register(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const username = asString(body.username).trim()
  const password = asString(body.password)
  const nickname = asString(body.nickname).trim()

  if (!/^[A-Za-z0-9_]{4,32}$/.test(username)) return failure('用户名需为 4-32 位字母、数字或下划线')
  if (password.length < 6 || password.length > 20) return failure('密码长度需为 6-20 位')
  if (nickname.length < 1 || nickname.length > 32) return failure('昵称长度需为 1-32 位')

  const db = getDb()
  if (db.users.some((user) => user.username.toLowerCase() === username.toLowerCase())) {
    return failure('用户名已存在')
  }

  const id = db.seq.user + 1
  db.seq.user = id
  const now = formatDateTime(new Date())
  db.users.push({
    id,
    username,
    password,
    nickname,
    role: 0,
    status: 1,
    lastActiveAt: null,
    activeDays: 0,
    streakDays: 0,
    vaultGoal: 1000,
    createdAt: now,
  })
  db.seq.goal += 1
  db.vaultGoals.push({
    id: db.seq.goal,
    userId: id,
    name: '心愿目标',
    targetAmount: 1000,
    icon: null,
    color: null,
    sortOrder: 0,
    status: 1,
    createdAt: now,
    updatedAt: now,
  })
  saveDb()
  return success({ userId: id })
}

export function login(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const username = asString(body.username).trim()
  const password = asString(body.password)
  if (!username || !password) return failure('用户名和密码不能为空')

  const user = getDb().users.find((item) => item.username.toLowerCase() === username.toLowerCase())
  if (!user || user.password !== password) return failure('用户名或密码错误')
  if (user.status === 0) return failure('该账号已被管理员禁用', 403)

  touchUserActivity(user.id)
  return success({
    token: createMockToken(user.id),
    userId: user.id,
    username: user.username,
    nickname: user.nickname,
    role: user.role ?? 0,
  })
}

export function me(request: MockRequest): MockResponse {
  const user = getDb().users.find((item) => item.id === request.userId)
  if (!user) return failure('用户不存在', 401)
  return success(userInfo(user))
}

export function updateProfile(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const nickname = asString(body.nickname).trim()
  if (nickname.length < 1 || nickname.length > 32) {
    return failure('昵称需为 1-32 个字符')
  }

  const user = getDb().users.find((item) => item.id === request.userId)
  if (!user) return failure('用户不存在', 401)
  user.nickname = nickname
  saveDb()
  return success(userInfo(user))
}

export function changePassword(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const oldPassword = asString(body.oldPassword)
  const newPassword = asString(body.newPassword)
  if (!oldPassword) return failure('请输入原密码')
  if (newPassword.length < 6 || newPassword.length > 20) return failure('新密码长度需为 6-20 位')

  const user = getDb().users.find((item) => item.id === request.userId)
  if (!user) return failure('用户不存在', 401)
  if (user.password !== oldPassword) return failure('原密码不正确')
  if (newPassword === oldPassword) return failure('新密码不能与原密码相同')

  user.password = newPassword
  saveDb()
  return success(null)
}

export function logout(): MockResponse {
  return success(null)
}

const AI_CONFIG_STORAGE_KEY = 'student_ledger:ai-config:v1'

function readAiConfigMap(): Record<string, { apiKey?: string }> {
  try {
    if (typeof localStorage === 'undefined') return {}
    const raw = localStorage.getItem(AI_CONFIG_STORAGE_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw) as unknown
    return typeof parsed === 'object' && parsed !== null
      ? (parsed as Record<string, { apiKey?: string }>)
      : {}
  } catch {
    return {}
  }
}

function requireAdmin(userId: number): MockResponse | null {
  const user = getDb().users.find((item) => item.id === userId)
  if (!user) return failure('用户不存在', 401)
  if (user.status === 0) return failure('该账号已被管理员禁用', 403)
  if (user.role !== 1) return failure('仅管理员可访问该功能', 403)
  return null
}

const ADMIN_CATEGORY_GROUPS: Array<{
  categoryName: string
  icon: string
  color: string
  categoryIds: number[]
}> = [
  { categoryName: '餐饮美食', icon: 'Utensils', color: '#FF6B6B', categoryIds: [1, 2] },
  { categoryName: '生活日用', icon: 'ShoppingBag', color: '#20C997', categoryIds: [5, 10] },
  { categoryName: '交通出行', icon: 'Bus', color: '#4DABF7', categoryIds: [3] },
  { categoryName: '学习资料', icon: 'BookOpen', color: '#5C7CFA', categoryIds: [4] },
  { categoryName: '数码娱乐', icon: 'Gamepad2', color: '#845EF7', categoryIds: [6] },
  { categoryName: '服饰美妆', icon: 'Shirt', color: '#F06595', categoryIds: [7] },
  { categoryName: '社交聚会', icon: 'Users', color: '#FF922B', categoryIds: [9] },
  { categoryName: '医疗健康', icon: 'HeartPulse', color: '#FF8787', categoryIds: [8] },
]

export function adminOverview(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const db = getDb()
  const today = todayStr()
  const aiMap = readAiConfigMap()
  const expenses = db.records.filter((record) => record.type === 1 && record.deleted !== 1)
  const totalAmount = expenses.reduce((sum, record) => sum + record.amount, 0)

  const categoryShares: AdminCategoryShare[] = ADMIN_CATEGORY_GROUPS.map((group) => {
    const matched = expenses.filter((record) => group.categoryIds.includes(record.categoryId))
    const amount = matched.reduce((sum, record) => sum + record.amount, 0)
    const percentage = totalAmount > 0 ? Number(((amount / totalAmount) * 100).toFixed(1)) : 0
    return {
      categoryName: group.categoryName,
      icon: group.icon,
      color: group.color,
      percentage,
      recordCount: matched.length,
    }
  })

  const overview: AdminOverview = {
    totalUsers: db.users.length,
    todayActiveUsers: db.users.filter((user) => user.lastActiveAt?.startsWith(today)).length,
    totalRecords: expenses.length,
    aiAdoptedUsers: db.users.filter((user) => Boolean(aiMap[String(user.id)]?.apiKey)).length,
    categoryShares,
  }
  return success(overview)
}

export function adminListUsers(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const db = getDb()
  const month = currentMonth()
  const aiMap = readAiConfigMap()
  const page = Math.max(1, asNumber(request.query.get('page')) ?? 1)
  const size = Math.min(100, Math.max(1, asNumber(request.query.get('size')) ?? 10))
  const keyword = (request.query.get('keyword') ?? '').trim().toLowerCase()
  const statusParam = request.query.get('status')
  const hasAiParam = request.query.get('hasAi')
  const sortBy = (request.query.get('sortBy') ?? 'lastActiveAt') as AdminSortField
  const sortOrder = request.query.get('sortOrder') === 'asc' ? 'asc' : 'desc'

  let list: AdminUser[] = db.users.map((user) => {
    const budget = getBudgetOverview(db, user.id, month)
    const budgetStatus: AdminBudgetStatus = !budget.hasBudget
      ? 'UNSET'
      : budget.remainingAmount < 0
        ? 'OVER'
        : 'NORMAL'
    return {
      id: user.id,
      username: user.username,
      nickname: user.nickname,
      role: user.role ?? 0,
      status: user.status ?? 1,
      recordCount: db.records.filter(
        (record) => record.userId === user.id && record.type === 1 && record.deleted !== 1,
      ).length,
      activeDays: user.activeDays ?? 0,
      streakDays: user.streakDays ?? 0,
      hasAiConfig: Boolean(aiMap[String(user.id)]?.apiKey),
      hasVaultGoal: db.vaultGoals.some((goal) => goal.userId === user.id),
      budgetStatus,
      lastActiveAt: user.lastActiveAt ?? null,
      createdAt: user.createdAt,
    }
  })

  if (keyword) {
    list = list.filter(
      (user) =>
        user.username.toLowerCase().includes(keyword) ||
        user.nickname.toLowerCase().includes(keyword),
    )
  }
  if (statusParam === '0' || statusParam === '1') {
    const status = Number(statusParam) as 0 | 1
    list = list.filter((user) => user.status === status)
  }
  if (hasAiParam === 'true' || hasAiParam === 'false') {
    const hasAi = hasAiParam === 'true'
    list = list.filter((user) => user.hasAiConfig === hasAi)
  }

  const direction = sortOrder === 'asc' ? 1 : -1
  list.sort((a, b) => {
    if (sortBy === 'activeDays') return (a.activeDays - b.activeDays) * direction || a.id - b.id
    if (sortBy === 'streakDays') return (a.streakDays - b.streakDays) * direction || a.id - b.id
    const left = a.lastActiveAt ?? ''
    const right = b.lastActiveAt ?? ''
    return left.localeCompare(right) * direction || a.id - b.id
  })

  const total = list.length
  const start = (page - 1) * size
  return success({
    total,
    page,
    size,
    list: list.slice(start, start + size),
  })
}

export function adminCreateUser(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const body = asBody(request.body)
  const username = asString(body.username).trim()
  const password = asString(body.password)
  const nickname = asString(body.nickname).trim()
  const roleNum = asNumber(body.role) ?? 0

  if (!/^[A-Za-z0-9_]{4,32}$/.test(username)) return failure('用户名需为 4-32 位字母、数字或下划线')
  if (password.length < 6 || password.length > 20) return failure('密码长度需为 6-20 位')
  if (nickname.length < 1 || nickname.length > 32) return failure('昵称长度需为 1-32 位')
  if (roleNum !== 0 && roleNum !== 1) return failure('角色仅支持 0（普通用户）或 1（管理员）')

  const db = getDb()
  if (db.users.some((user) => user.username.toLowerCase() === username.toLowerCase())) {
    return failure('用户名已存在')
  }

  const id = db.seq.user + 1
  db.seq.user = id
  const now = formatDateTime(new Date())
  db.users.push({
    id,
    username,
    password,
    nickname,
    role: roleNum as UserRole,
    status: 1,
    lastActiveAt: null,
    activeDays: 0,
    streakDays: 0,
    vaultGoal: 1000,
    createdAt: now,
  })
  db.seq.goal += 1
  db.vaultGoals.push({
    id: db.seq.goal,
    userId: id,
    name: '心愿目标',
    targetAmount: 1000,
    icon: null,
    color: null,
    sortOrder: 0,
    status: 1,
    createdAt: now,
    updatedAt: now,
  })
  saveDb()
  return success({ id })
}

export function adminUpdateUser(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const id = pathId(request.path)
  if (id === null) return failure('用户 ID 不合法')
  const db = getDb()
  const target = db.users.find((user) => user.id === id)
  if (!target) return failure('用户不存在')

  const body = asBody(request.body)
  const nickname = asString(body.nickname).trim()
  const roleNum = asNumber(body.role)
  if (nickname.length < 1 || nickname.length > 32) return failure('昵称长度需为 1-32 位')
  if (roleNum !== 0 && roleNum !== 1) return failure('角色仅支持 0（普通用户）或 1（管理员）')
  if (target.id === request.userId && roleNum !== 1) {
    return failure('不允许取消当前登录管理员的角色')
  }

  target.nickname = nickname
  target.role = roleNum as UserRole
  saveDb()
  return success(null)
}

export function adminDeleteUser(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const id = pathId(request.path)
  if (id === null) return failure('用户 ID 不合法')
  if (id === request.userId) return failure('不允许删除当前登录账号')

  const db = getDb()
  const target = db.users.find((user) => user.id === id)
  if (!target) return failure('用户不存在')
  if (target.role === 1 && db.users.filter((user) => user.role === 1).length <= 1) {
    return failure('系统至少需要保留一个管理员账号')
  }

  db.users = db.users.filter((user) => user.id !== id)
  db.records = db.records.filter((item) => item.userId !== id)
  db.categories = db.categories.filter((item) => item.userId !== id)
  db.budgets = db.budgets.filter((item) => item.userId !== id)
  db.vaultGoals = db.vaultGoals.filter((item) => item.userId !== id)
  db.vaultRecords = db.vaultRecords.filter((item) => item.userId !== id)
  db.templates = db.templates.filter((item) => item.userId !== id)
  db.reports = db.reports.filter((item) => item.userId !== id)
  saveDb()
  return success(null)
}

export function adminUpdateStatus(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const id = pathId(request.path)
  if (id === null) return failure('用户 ID 不合法')
  const body = asBody(request.body)
  const status = asNumber(body.status)
  if (status !== 0 && status !== 1) return failure('状态仅支持 0（禁用）或 1（启用）')
  if (id === request.userId && status === 0) return failure('不允许禁用当前登录账号')

  const target = getDb().users.find((user) => user.id === id)
  if (!target) return failure('用户不存在')
  target.status = status
  saveDb()
  return success(null)
}

export function adminResetPassword(request: MockRequest): MockResponse {
  const denied = requireAdmin(request.userId)
  if (denied) return denied

  const id = pathId(request.path)
  if (id === null) return failure('用户 ID 不合法')
  const target = getDb().users.find((user) => user.id === id)
  if (!target) return failure('用户不存在')
  target.password = '123456'
  saveDb()
  return success(null)
}

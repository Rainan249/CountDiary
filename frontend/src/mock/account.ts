import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, saveDb } from './db'
import type { MockUser } from './db'
import { addDays, formatDateTime, round2, todayStr } from './date'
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
    (record) => record.userId === user.id && record.type === 1,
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

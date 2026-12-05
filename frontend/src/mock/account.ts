import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, saveDb } from './db'
import type { MockUser } from './db'
import { formatDateTime } from './date'
import { createMockToken } from './token'

function userInfo(user: MockUser): Record<string, unknown> {
  return {
    id: user.id,
    username: user.username,
    nickname: user.nickname,
    role: user.role ?? 0,
    status: user.status ?? 1,
    lastActiveAt: user.lastActiveAt ?? null,
    createdAt: user.createdAt,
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
    createdAt: formatDateTime(new Date()),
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

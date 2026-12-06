import type { VaultGoal, VaultRecordItem, VaultRecordType, VaultSourceTag, VaultSummary } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, nextId, saveDb } from './db'
import type { StoredVaultGoal, StoredVaultRecord } from './db'
import {
  currentMonth,
  formatDateTime,
  isValidDateString,
  round2,
  shiftMonth,
  todayStr,
} from './date'
import { monthBounds, recordsInRange } from './stats'

const DEPOSIT_TAGS: VaultSourceTag[] = ['兼职奖学金', '月末结余转入', '红包回血', '其他存入']
const WITHDRAW_TAG: VaultSourceTag = '心愿支取'
const DEFAULT_GOAL = 1000
const DEFAULT_GOAL_NAME = '心愿目标'
const GOAL_ACTIVE = 1
const GOAL_ARCHIVED = 2

function goalsOf(userId: number): StoredVaultGoal[] {
  return getDb()
    .vaultGoals.filter((goal) => goal.userId === userId)
    .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
}

function ensureDefaultGoal(userId: number): StoredVaultGoal {
  const existing = goalsOf(userId)[0]
  if (existing) return existing
  const now = formatDateTime(new Date())
  const user = getDb().users.find((item) => item.id === userId)
  const goal: StoredVaultGoal = {
    id: nextId('goal'),
    userId,
    name: DEFAULT_GOAL_NAME,
    targetAmount: round2(user?.vaultGoal && user.vaultGoal > 0 ? user.vaultGoal : DEFAULT_GOAL),
    icon: null,
    color: null,
    sortOrder: 0,
    status: GOAL_ACTIVE,
    createdAt: now,
    updatedAt: now,
  }
  getDb().vaultGoals.push(goal)
  saveDb()
  return goal
}

function sortedRecords(userId: number): StoredVaultRecord[] {
  return getDb()
    .vaultRecords.filter((record) => record.userId === userId)
    .sort((a, b) => b.recordDate.localeCompare(a.recordDate) || b.id - a.id)
}

function balanceOf(userId: number, goalId?: number): number {
  const balance = getDb()
    .vaultRecords.filter(
      (record) =>
        record.userId === userId && (goalId === undefined || record.goalId === goalId),
    )
    .reduce((sum, record) => sum + (record.type === 2 ? -record.amount : record.amount), 0)
  return round2(balance)
}

function toItem(record: StoredVaultRecord, goalName: string): VaultRecordItem {
  return {
    id: record.id,
    goalId: record.goalId ?? 0,
    goalName,
    type: record.type,
    sourceTag: record.sourceTag,
    amount: record.amount,
    recordDate: record.recordDate,
    remark: record.remark,
    createdAt: record.createdAt,
  }
}

export function listGoals(userId: number): VaultGoal[] {
  const goals = goalsOf(userId)
  if (goals.length === 0) goals.push(ensureDefaultGoal(userId))
  const allRecords = sortedRecords(userId)
  const fallbackGoalId = goals[0]!.id
  const balances = new Map<number, number>()
  const counts = new Map<number, number>()
  for (const record of allRecords) {
    const goalId = record.goalId ?? fallbackGoalId
    balances.set(goalId, round2((balances.get(goalId) ?? 0) + (record.type === 2 ? -record.amount : record.amount)))
    counts.set(goalId, (counts.get(goalId) ?? 0) + 1)
  }
  return goals.map((goal) => {
    const balance = round2(balances.get(goal.id) ?? 0)
    const targetAmount = round2(goal.targetAmount)
    return {
      id: goal.id,
      name: goal.name,
      targetAmount,
      balance,
      progressRate: targetAmount > 0 ? round2((Math.max(0, balance) / targetAmount) * 100) : 0,
      remaining: Math.max(0, round2(targetAmount - balance)),
      recordCount: counts.get(goal.id) ?? 0,
      icon: goal.icon,
      color: goal.color,
      status: goal.status,
    }
  })
}

function resolveGoal(userId: number, goalId?: number): StoredVaultGoal | null {
  if (goalId !== undefined) {
    return (
      getDb().vaultGoals.find((goal) => goal.id === goalId && goal.userId === userId) ?? null
    )
  }
  return ensureDefaultGoal(userId)
}

function hasTransfer(userId: number, month: string): boolean {
  return getDb().vaultRecords.some(
    (record) => record.userId === userId && record.transferMonth === month,
  )
}

function monthSurplus(userId: number, month: string): number {
  if (hasTransfer(userId, month)) return 0
  const db = getDb()
  const budget = db.budgets.find((item) => item.userId === userId && item.targetMonth === month)
  const bounds = monthBounds(month)
  if (!budget || !bounds) return 0
  const expense = round2(
    recordsInRange(db, userId, bounds.start, bounds.end)
      .filter((record) => record.type === 1)
      .reduce((sum, record) => sum + record.amount, 0),
  )
  const surplus = round2(budget.amount - expense)
  return surplus > 0 ? surplus : 0
}

export function getSummary(request: MockRequest): MockResponse {
  const goals = listGoals(request.userId)
  const fallbackGoalId = goals[0]?.id
  const goalNames = new Map(goals.map((goal) => [goal.id, goal.name]))
  const records = sortedRecords(request.userId)
  const totalBalance = round2(goals.reduce((sum, goal) => sum + goal.balance, 0))
  const goalAmount = round2(goals.reduce((sum, goal) => sum + goal.targetAmount, 0))
  const lastMonth = shiftMonth(currentMonth(), -1)
  const summary: VaultSummary = {
    totalBalance,
    goalAmount,
    progressRate: goalAmount > 0 ? round2((Math.max(0, totalBalance) / goalAmount) * 100) : 0,
    lastMonth,
    lastMonthSurplus: monthSurplus(request.userId, lastMonth),
    goals,
    records: records.slice(0, 10).map((record) => {
      const goalId = record.goalId ?? fallbackGoalId ?? 0
      return toItem(record, goalNames.get(goalId) ?? '')
    }),
  }
  return success(summary)
}

export function getGoals(request: MockRequest): MockResponse {
  return success(listGoals(request.userId))
}

export function createGoal(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const name = asString(body.name).trim()
  const targetAmount = asNumber(body.targetAmount)
  const icon = asString(body.icon).trim()
  const color = asString(body.color).trim()

  if (!name) return failure('目标名称不能为空')
  if (name.length > 32) return failure('目标名称最长 32 个字符')
  if (targetAmount === null || targetAmount <= 0) return failure('目标金额必须大于 0')
  if (targetAmount > 99999999.99) return failure('金额超出允许范围')
  if (icon.length > 50) return failure('图标标识最长 50 个字符')
  if (color.length > 16) return failure('颜色值最长 16 个字符')

  const now = formatDateTime(new Date())
  const goal: StoredVaultGoal = {
    id: nextId('goal'),
    userId: request.userId,
    name,
    targetAmount: round2(targetAmount),
    icon: icon || null,
    color: color || null,
    sortOrder: goalsOf(request.userId).length,
    status: GOAL_ACTIVE,
    createdAt: now,
    updatedAt: now,
  }
  getDb().vaultGoals.push(goal)
  saveDb()
  return success({ id: goal.id })
}

export function updateGoal(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('目标 ID 不合法')
  const goal = getDb().vaultGoals.find(
    (item) => item.id === id && item.userId === request.userId,
  )
  if (!goal) return failure('心愿目标不存在')

  const body = asBody(request.body)
  if (body.name !== undefined) {
    const name = asString(body.name).trim()
    if (!name) return failure('目标名称不能为空')
    if (name.length > 32) return failure('目标名称最长 32 个字符')
    goal.name = name
  }
  if (body.targetAmount !== undefined) {
    const targetAmount = asNumber(body.targetAmount)
    if (targetAmount === null || targetAmount <= 0) return failure('目标金额必须大于 0')
    if (targetAmount > 99999999.99) return failure('金额超出允许范围')
    goal.targetAmount = round2(targetAmount)
  }
  if (body.icon !== undefined) {
    const icon = asString(body.icon).trim()
    if (icon.length > 50) return failure('图标标识最长 50 个字符')
    goal.icon = icon || null
  }
  if (body.color !== undefined) {
    const color = asString(body.color).trim()
    if (color.length > 16) return failure('颜色值最长 16 个字符')
    goal.color = color || null
  }
  if (body.status !== undefined) {
    const status = asNumber(body.status)
    if (status !== GOAL_ACTIVE && status !== GOAL_ARCHIVED) {
      return failure('目标状态仅支持 1（进行中）或 2（已归档）')
    }
    goal.status = status
  }
  goal.updatedAt = formatDateTime(new Date())
  saveDb()
  return success(null)
}

export function deleteGoal(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('目标 ID 不合法')
  const db = getDb()
  const goal = db.vaultGoals.find((item) => item.id === id && item.userId === request.userId)
  if (!goal) return failure('心愿目标不存在')
  const count = db.vaultRecords.filter(
    (record) => record.userId === request.userId && record.goalId === id,
  ).length
  if (count > 0) {
    return failure(`「${goal.name}」下已有 ${count} 笔流水，请先清空流水或改为归档`)
  }
  db.vaultGoals = db.vaultGoals.filter((item) => item.id !== id)
  saveDb()
  return success(null)
}

export function createRecord(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const goalId = asNumber(body.goalId)
  const type = asNumber(body.type)
  const sourceTag = asString(body.sourceTag).trim()
  const amount = asNumber(body.amount)
  const recordDate = asString(body.recordDate)
  const remark = asString(body.remark).trim()

  if (goalId === null) return failure('请选择流水所属的心愿目标')
  const goal = resolveGoal(request.userId, goalId)
  if (!goal) return failure('心愿目标不存在')
  if (type !== 1 && type !== 2) return failure('小金库类型仅支持 1（存入）或 2（取出）')
  if (type === 1 && !DEPOSIT_TAGS.includes(sourceTag as VaultSourceTag)) {
    return failure('存入记录的来源标签仅支持：兼职奖学金、月末结余转入、红包回血、其他存入')
  }
  if (type === 2 && sourceTag !== WITHDRAW_TAG) {
    return failure('取出记录的来源标签只能为「心愿支取」')
  }
  if (type === 1 && goal.status === GOAL_ARCHIVED) {
    return failure(`「${goal.name}」已归档，不能继续存入`)
  }
  if (amount === null || amount <= 0) return failure('金额必须大于 0')
  if (amount > 99999999.99) return failure('金额超出允许范围')
  if (Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) {
    return failure('金额最多保留 2 位小数')
  }
  if (!isValidDateString(recordDate)) return failure('recordDate 格式需为 YYYY-MM-DD')
  if (remark.length > 200) return failure('备注最多 200 个字符')
  if (type === 2 && amount > balanceOf(request.userId, goal.id)) {
    return failure(`「${goal.name}」余额不足，无法取出`)
  }

  const id = nextId('vault')
  getDb().vaultRecords.push({
    id,
    userId: request.userId,
    goalId: goal.id,
    type: type as VaultRecordType,
    sourceTag: sourceTag as VaultSourceTag,
    amount: round2(amount),
    recordDate,
    transferMonth: null,
    remark,
    createdAt: formatDateTime(new Date()),
  })
  saveDb()
  return success({ id })
}

export function deleteRecord(request: MockRequest): MockResponse {
  const id = pathId(request.path)
  if (id === null) return failure('小金库记录 ID 不合法')
  const db = getDb()
  const record = db.vaultRecords.find((item) => item.id === id)
  if (!record) return failure('小金库记录不存在')
  if (record.userId !== request.userId) return failure('无权操作该小金库记录', 403)

  db.vaultRecords = db.vaultRecords.filter((item) => item.id !== id)
  saveDb()
  return success(null)
}

export function transferSurplus(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const requestedMonth = asString(body.month).trim()
  const month = requestedMonth || shiftMonth(currentMonth(), -1)
  if (!monthBounds(month)) return failure('month 格式需为 YYYY-MM')
  if (month >= currentMonth()) return failure('只能转入已结束月份的生活费结余')

  const requestedGoalId = asNumber(body.goalId)
  const goal = resolveGoal(request.userId, requestedGoalId === null ? undefined : requestedGoalId)
  if (!goal) return failure('心愿目标不存在')
  if (goal.status === GOAL_ARCHIVED) return failure(`「${goal.name}」已归档，不能转入结余`)
  if (hasTransfer(request.userId, month)) {
    return failure('该月结余已转入小金库，请勿重复操作')
  }

  const db = getDb()
  const budget = db.budgets.find(
    (item) => item.userId === request.userId && item.targetMonth === month,
  )
  if (!budget) return failure('该月未设置生活费额度，无法计算结余')
  const surplus = monthSurplus(request.userId, month)
  if (surplus <= 0) return failure('该月没有可转入的生活费结余')

  const id = nextId('vault')
  db.vaultRecords.push({
    id,
    userId: request.userId,
    goalId: goal.id,
    type: 1,
    sourceTag: '月末结余转入',
    amount: surplus,
    recordDate: todayStr(),
    transferMonth: month,
    remark: `${month} 生活费结余转入「${goal.name}」`,
    createdAt: formatDateTime(new Date()),
  })
  saveDb()
  return success({ recordId: id, month, amount: surplus })
}

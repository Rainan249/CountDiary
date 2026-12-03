import type { VaultRecordItem, VaultRecordType, VaultSourceTag, VaultSummary } from '@/types'
import { asBody, asNumber, asString, failure, pathId, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, nextId, saveDb } from './db'
import type { StoredVaultRecord } from './db'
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

function toItem(record: StoredVaultRecord): VaultRecordItem {
  return {
    id: record.id,
    type: record.type,
    sourceTag: record.sourceTag,
    amount: record.amount,
    recordDate: record.recordDate,
    remark: record.remark,
    createdAt: record.createdAt,
  }
}

function sortedRecords(userId: number): StoredVaultRecord[] {
  return getDb()
    .vaultRecords.filter((record) => record.userId === userId)
    .sort((a, b) => b.recordDate.localeCompare(a.recordDate) || b.id - a.id)
}

function balanceOf(userId: number): number {
  const balance = getDb()
    .vaultRecords.filter((record) => record.userId === userId)
    .reduce((sum, record) => sum + (record.type === 2 ? -record.amount : record.amount), 0)
  return round2(balance)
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
  const db = getDb()
  const user = db.users.find((item) => item.id === request.userId)
  const records = sortedRecords(request.userId)
  const totalBalance = balanceOf(request.userId)
  const goalAmount = user?.vaultGoal ?? DEFAULT_GOAL
  const lastMonth = shiftMonth(currentMonth(), -1)
  const summary: VaultSummary = {
    totalBalance,
    goalAmount,
    progressRate: goalAmount > 0 ? round2((Math.max(0, totalBalance) / goalAmount) * 100) : 0,
    lastMonth,
    lastMonthSurplus: monthSurplus(request.userId, lastMonth),
    records: records.slice(0, 10).map(toItem),
  }
  return success(summary)
}

export function createRecord(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const type = asNumber(body.type)
  const sourceTag = asString(body.sourceTag).trim()
  const amount = asNumber(body.amount)
  const recordDate = asString(body.recordDate)
  const remark = asString(body.remark).trim()

  if (type !== 1 && type !== 2) return failure('小金库类型仅支持 1（存入）或 2（取出）')
  if (type === 1 && !DEPOSIT_TAGS.includes(sourceTag as VaultSourceTag)) {
    return failure('存入记录的来源标签仅支持：兼职奖学金、月末结余转入、红包回血、其他存入')
  }
  if (type === 2 && sourceTag !== WITHDRAW_TAG) {
    return failure('取出记录的来源标签只能为「心愿支取」')
  }
  if (amount === null || amount <= 0) return failure('金额必须大于 0')
  if (amount > 99999999.99) return failure('金额超出允许范围')
  if (Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) {
    return failure('金额最多保留 2 位小数')
  }
  if (!isValidDateString(recordDate)) return failure('recordDate 格式需为 YYYY-MM-DD')
  if (remark.length > 200) return failure('备注最多 200 个字符')
  if (type === 2 && amount > balanceOf(request.userId)) {
    return failure('小金库余额不足，无法取出')
  }

  const id = nextId('vault')
  getDb().vaultRecords.push({
    id,
    userId: request.userId,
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

export function saveGoal(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const goalAmount = asNumber(body.goalAmount)
  if (goalAmount === null || goalAmount <= 0) return failure('心愿目标金额必须大于 0')
  if (goalAmount > 99999999.99) return failure('金额超出允许范围')

  const user = getDb().users.find((item) => item.id === request.userId)
  if (!user) return failure('用户不存在', 401)
  user.vaultGoal = round2(goalAmount)
  saveDb()
  return success(null)
}

export function transferSurplus(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const requestedMonth = asString(body.month).trim()
  const month = requestedMonth || shiftMonth(currentMonth(), -1)
  if (!monthBounds(month)) return failure('month 格式需为 YYYY-MM')
  if (month >= currentMonth()) return failure('只能转入已结束月份的生活费结余')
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
    type: 1,
    sourceTag: '月末结余转入',
    amount: surplus,
    recordDate: todayStr(),
    transferMonth: month,
    remark: `${month} 生活费结余转入`,
    createdAt: formatDateTime(new Date()),
  })
  saveDb()
  return success({ recordId: id, month, amount: surplus })
}

import type {
  AiStreamEvent,
  AiStreamHandlers,
  ChatPayload,
  Category,
  DiagnosisReport,
  VaultSourceTag,
} from '@/types'
import { asBody, asString, failure, success } from './http'
import type { MockRequest, MockResponse } from './http'
import { getDb, nextId, saveDb, findCategory } from './db'
import type { StoredRecord, StoredVaultRecord } from './db'
import { getToken } from '@/utils/token'
import { parseMockToken } from './token'
import {
  addDays,
  currentMonth,
  daysAgo,
  formatDate,
  formatDateTime,
  parseMonth,
  round2,
  shiftMonth,
  todayStr,
} from './date'
import { listGoals } from './vault'
import {
  getBudgetOverview,
  getCategoryRanking,
  getHeatmap,
  getLargestExpense,
  getOverview,
  monthBounds,
  recordsInRange,
} from './stats'

interface PendingIntent {
  kind: 'expense' | 'vault'
  categoryId: number
  recordDate: string
  remark: string
  sourceTag?: VaultSourceTag
  goalName?: string
}

interface ChatOutcome {
  text: string
  recordCreated: boolean
  vaultUpdated: boolean
  recordId?: number
  vaultRecordId?: number
}

const conversations = new Map<string, PendingIntent>()

const VAULT_DEPOSIT_HINTS = ['存进小金库', '存入小金库', '存起来', '攒起来', '兼职', '奖学金', '助学金', '家教', '工资', '闲鱼', '赚了']

const EXPENSE_CATEGORY_HINTS: Array<{ categoryId: number; keywords: string[] }> = [
  { categoryId: 2, keywords: ['奶茶', '咖啡', '瑞幸', '蜜雪', '柠檬水', '薯片', '零食', '饮料', '可乐', '酸奶', '水果', '关东煮'] },
  { categoryId: 3, keywords: ['地铁', '公交', '打车', '滴滴', '高铁', '火车', '单车', '车费', '机票'] },
  { categoryId: 4, keywords: ['书', '资料', '打印', '考研', '文具', '笔记本', '网课', '真题', '辅导'] },
  { categoryId: 5, keywords: ['洗衣', '纸巾', '日用', '超市', '洗发水', '牙膏', '水费', '电费', '话费', '校园网', '宽带', '快递费'] },
  { categoryId: 6, keywords: ['电影', '游戏', '网吧', '会员', '剧本杀', '唱歌', '篮球', '台球', '娱乐'] },
  { categoryId: 7, keywords: ['衣服', '鞋', '卫衣', '裤子', '化妆品', '洗面奶', '美妆', '袜子'] },
  { categoryId: 8, keywords: ['药', '医院', '感冒', '体检', '挂号', '维生素', '创可贴'] },
  { categoryId: 9, keywords: ['礼物', '生日', '请客', '聚会', '红包', '份子', '社团聚餐'] },
  { categoryId: 10, keywords: ['快递', '其他', '补办', '装订'] },
  {
    categoryId: 1,
    keywords: ['食堂', '麻辣烫', '牛肉面', '黄焖鸡', '盖饭', '烤冷面', '沙县', '外卖', '聚餐', '午饭', '晚饭', '早饭', '早餐', '午餐', '晚餐', '吃饭', '米饭', '面'],
  },
]

function money(value: number): string {
  return value.toFixed(2)
}

function parseAmount(text: string): number | null {
  const withUnit = /(\d+(?:\.\d{1,2})?)\s*(?:元|块钱|块)/.exec(text)
  if (withUnit?.[1]) {
    const value = Number(withUnit[1])
    return Number.isFinite(value) && value > 0 ? round2(value) : null
  }
  const withVerb = /(?:花了|消费了?|支出|用了|付了|充了|收到|到账|收入|赚了|进账)\s*(\d+(?:\.\d{1,2})?)/.exec(text)
  if (withVerb?.[1]) {
    const value = Number(withVerb[1])
    return Number.isFinite(value) && value > 0 ? round2(value) : null
  }
  const bare = /(?:^|[^\d])(\d+\.\d{1,2})(?:[^\d]|$)/.exec(text)
  if (bare?.[1]) {
    const value = Number(bare[1])
    return Number.isFinite(value) && value > 0 ? round2(value) : null
  }
  return null
}

function parseRecordDate(text: string): string {
  if (/大前天/.test(text)) return daysAgo(3)
  if (/前天/.test(text)) return daysAgo(2)
  if (/昨天|昨晚/.test(text)) return daysAgo(1)
  if (/今天|今晚|刚刚|刚才/.test(text)) return todayStr()

  const match = /(\d{1,2})月(\d{1,2})[日号]?/.exec(text)
  if (match?.[1] && match[2]) {
    const now = new Date()
    const monthIndex = Number(match[1]) - 1
    const day = Number(match[2])
    let date = new Date(now.getFullYear(), monthIndex, day)
    if (date.getMonth() === monthIndex && date.getDate() === day) {
      const todayDate = new Date(now.getFullYear(), now.getMonth(), now.getDate())
      if (date.getTime() > todayDate.getTime()) date = new Date(now.getFullYear() - 1, monthIndex, day)
      return formatDate(date)
    }
  }
  return todayStr()
}

function matchCategoryByName(text: string): Category | undefined {
  return getDb().categories.find(
    (item) => item.type === 1 && (text.includes(item.name) || text.includes(item.name.slice(0, 2))),
  )
}

function parseCategoryId(text: string): number {
  const named = matchCategoryByName(text)
  if (named) return named.id
  for (const item of EXPENSE_CATEGORY_HINTS) {
    if (item.keywords.some((keyword) => text.includes(keyword))) return item.categoryId
  }
  return 10
}

function wantsVaultDeposit(text: string): boolean {
  if (VAULT_DEPOSIT_HINTS.some((hint) => text.includes(hint))) return true
  return /收到/.test(text) && /红包/.test(text)
}

function vaultSourceTag(text: string): VaultSourceTag {
  if (/红包/.test(text)) return '红包回血'
  if (/兼职|奖学金|助学金|家教|工资|勤工|补贴|赚了/.test(text)) return '兼职奖学金'
  return '其他存入'
}

function deriveRemark(text: string, category: Category): string {
  const remark = text
    .replace(/(\d+(?:\.\d{1,2})?)\s*(?:元|块钱|块)/g, '')
    .replace(/(花了|消费了?|支出|支付|收到|到账|进账|收入|赚了|付了|充了)/g, ' ')
    .replace(/[，,。.!！?？]/g, ' ')
    .replace(/(帮我|请|麻烦)?(记一笔|记一下|记账|记录一下)/g, '')
    .replace(/(今天|昨天|前天|大前天|刚刚|刚才|中午|晚上|早上)/g, '')
    .replace(/^\s*(在|去|我|了)/, '')
    .replace(/了$/, '')
    .replace(/\s+/g, ' ')
    .trim()
  const fallback = category.name
  const value = remark.length > 0 ? remark : fallback
  return value.slice(0, 60)
}

function wantsSummary(text: string): boolean {
  return /(花了多少|消费多少|支出多少|预算|生活费|小金库|攒了|存了|还剩|结余|用超|零消费|花了多少钱)/.test(text)
}

function wantsRecent(text: string): boolean {
  return /(最近|刚记|核对|查一下|看看|记录)/.test(text) && /(账单|记录|消费|明细)/.test(text)
}

function summaryPeriod(text: string): { startDate: string; endDate: string; label: string } {
  const today = todayStr()
  if (/今天/.test(text)) return { startDate: today, endDate: today, label: '今天' }
  if (/本周|这周/.test(text)) {
    const now = new Date()
    const weekday = (now.getDay() + 6) % 7
    return { startDate: addDays(today, -weekday), endDate: today, label: '本周' }
  }
  if (/上个月|上月/.test(text)) {
    const month = shiftMonth(currentMonth(), -1)
    const bounds = monthBounds(month)
    return bounds
      ? { startDate: bounds.start, endDate: bounds.end, label: '上月' }
      : { startDate: today, endDate: today, label: '今天' }
  }
  const bounds = monthBounds(currentMonth())
  return bounds
    ? { startDate: bounds.start, endDate: bounds.end, label: '本月' }
    : { startDate: today, endDate: today, label: '今天' }
}

function vaultBalance(userId: number): number {
  const balance = getDb()
    .vaultRecords.filter((record) => record.userId === userId)
    .reduce((sum, record) => sum + (record.type === 2 ? -record.amount : record.amount), 0)
  return round2(balance)
}

function describeSummary(userId: number, text: string): string {
  const db = getDb()
  const period = summaryPeriod(text)
  const records = recordsInRange(db, userId, period.startDate, period.endDate).filter(
    (record) => record.type === 1,
  )
  const expense = round2(records.reduce((sum, record) => sum + record.amount, 0))
  const namedCategory = matchCategoryByName(text)
  const matchedCategoryId = EXPENSE_CATEGORY_HINTS.find((item) =>
    item.keywords.some((keyword) => text.includes(keyword)),
  )?.categoryId
  const category =
    namedCategory ?? (matchedCategoryId === undefined ? undefined : findCategory(matchedCategoryId))

  if (category) {
    const matched = records.filter((record) => record.categoryId === category.id)
    const categoryExpense = round2(matched.reduce((sum, record) => sum + record.amount, 0))
    return `${period.label}「${category.name}」共花了 ${money(categoryExpense)} 元，共 ${matched.length} 笔。${
      period.label
    }总支出 ${money(expense)} 元。`
  }

  let budgetText = ''
  if (/预算|生活费|还剩|结余|用超/.test(text)) {
    const budget = getBudgetOverview(db, userId, currentMonth())
    budgetText = budget.hasBudget
      ? `\n本月生活费额度 ${money(budget.budgetAmount)} 元，已使用 ${budget.usageRate.toFixed(2)}%，${
          budget.remainingAmount >= 0 ? `还剩 ${money(budget.remainingAmount)} 元` : `已超支 ${money(-budget.remainingAmount)} 元`
        }，日均可用 ${money(budget.dailyAvailable)} 元。`
      : '\n本月还没有设置生活费额度，可以在预算卡片里设置一个金额，我会按天帮你算可用额度。'
  }

  const ranking = getCategoryRanking(db, userId, period.startDate, period.endDate).slice(0, 3)
  const rankingText = ranking.length
    ? ranking.map((item) => `${item.categoryName} ${money(item.totalAmount)} 元`).join('、')
    : '暂无支出'

  return `${period.label}（${period.startDate} ~ ${period.endDate}）支出 ${money(expense)} 元，共 ${
    records.length
  } 笔。\n支出 Top3：${rankingText}。\n小金库余额 ${money(vaultBalance(userId))} 元。${budgetText}`
}

function describeRecent(userId: number): string {
  const db = getDb()
  const limit = 5
  const records = db.records
    .filter((record) => record.userId === userId && record.type === 1 && record.deleted !== 1)
    .sort((a, b) => b.recordDate.localeCompare(a.recordDate) || b.id - a.id)
    .slice(0, limit)
  if (records.length === 0) return '你还没有任何账单记录，直接对我说“午饭食堂牛肉面16.5元”就能开始记账。'
  const lines = records.map((record) => {
    const category = db.categories.find((item) => item.id === record.categoryId)
    return `· ${record.recordDate} ${category?.name ?? '未知分类'} -${money(record.amount)} 元${
      record.remark ? `（${record.remark}）` : ''
    }`
  })
  return `最近 ${records.length} 笔消费：\n${lines.join('\n')}`
}

function createAiRecord(
  userId: number,
  intent: PendingIntent,
  amount: number,
): { record: StoredRecord; category: Category } {
  const db = getDb()
  const category = findCategory(intent.categoryId) ?? {
    id: 10,
    name: '其他支出',
    type: 1 as const,
    icon: 'MoreHorizontal',
    color: '#868E96',
    sortOrder: 10,
  }
  const id = nextId('record')
  const record: StoredRecord = {
    id,
    userId,
    categoryId: category.id,
    type: 1,
    amount,
    recordDate: intent.recordDate,
    remark: intent.remark,
    source: 2,
    createdAt: formatDateTime(new Date()),
  }
  db.records.push(record)
  saveDb()
  return { record, category }
}

function replyForCreatedRecord(userId: number, record: StoredRecord, categoryName: string): string {
  const month = record.recordDate.slice(0, 7)
  const sameCategory = getDb().records.filter(
    (item) =>
      item.userId === userId &&
      item.type === 1 &&
      item.deleted !== 1 &&
      item.categoryId === record.categoryId &&
      item.recordDate.startsWith(month),
  )
  const categoryTotal = round2(sameCategory.reduce((sum, item) => sum + item.amount, 0))
  const monthExpense = getOverview(getDb(), userId, month).totalExpense
  const budget = getBudgetOverview(getDb(), userId, month)
  return `已记一笔消费：${categoryName} · ${money(record.amount)} 元\n日期 ${record.recordDate}，备注“${record.remark}”。本月累计支出 ${money(
    monthExpense,
  )} 元，其中${categoryName} ${money(categoryTotal)} 元。${
    budget.hasBudget ? `生活费剩余 ${money(budget.remainingAmount)} 元。` : ''
  }`
}

function createVaultDeposit(
  userId: number,
  amount: number,
  sourceTag: VaultSourceTag,
  recordDate: string,
  remark: string,
  goalName?: string,
): { record?: StoredVaultRecord; error?: string } {
  const db = getDb()
  const goals = listGoals(userId)
  const trimmedGoalName = goalName?.trim()

  let targetGoalId: number | null = null
  if (trimmedGoalName) {
    const exact = goals.find((item) => item.name === trimmedGoalName)
    if (exact) {
      if (exact.status === 2) {
        return { error: `目标「${exact.name}」已归档，无法继续存入，请换一个进行中的心愿目标。` }
      }
      targetGoalId = exact.id
    }
  }

  if (targetGoalId === null) {
    const activeGoal = goals.find((item) => item.status === 1)
    if (activeGoal) {
      targetGoalId = activeGoal.id
    } else {
      const now = formatDateTime(new Date())
      const newGoalId = nextId('goal')
      db.vaultGoals.push({
        id: newGoalId,
        userId,
        name: '心愿目标',
        targetAmount: 1000,
        icon: null,
        color: null,
        sortOrder: goals.length,
        status: 1,
        createdAt: now,
        updatedAt: now,
      })
      targetGoalId = newGoalId
    }
  }

  const id = nextId('vault')
  const record: StoredVaultRecord = {
    id,
    userId,
    goalId: targetGoalId,
    type: 1,
    sourceTag,
    amount,
    recordDate,
    transferMonth: null,
    remark,
    createdAt: formatDateTime(new Date()),
  }
  db.vaultRecords.push(record)
  saveDb()
  return { record }
}

function replyForVaultDeposit(userId: number, record: StoredVaultRecord): string {
  const goal = listGoals(userId).find((item) => item.id === record.goalId)
  return `已存入「${goal?.name ?? '心愿目标'}」：${record.sourceTag} · ${money(record.amount)} 元\n日期 ${
    record.recordDate
  }，备注“${record.remark || '无'}”。该目标余额 ${money(goal?.balance ?? 0)} 元，小金库总余额 ${money(
    vaultBalance(userId),
  )} 元。`
}

function askForAmount(pending: PendingIntent): string {
  if (pending.kind === 'vault') {
    return `好呀，这笔「${pending.sourceTag ?? '其他存入'}」收入多少钱呢？告诉我金额（例如 200 元）我就帮你存进小金库。`
  }
  const category = findCategory(pending.categoryId)
  return `好呀，${category?.name ?? '这笔'}我记下来了，具体花了多少钱呢？告诉我金额（例如 15 元）我就帮你入账。`
}

function createIntent(text: string): PendingIntent {
  const categoryId = parseCategoryId(text)
  const category = findCategory(categoryId) ?? findCategory(10)!
  return {
    kind: 'expense',
    categoryId,
    recordDate: parseRecordDate(text),
    remark: deriveRemark(text, category),
  }
}

function parseGoalName(userId: number, text: string): string | undefined {
  const goals = [...listGoals(userId)].sort((a, b) => b.name.length - a.name.length)
  for (const goal of goals) {
    if (goal.name && text.includes(goal.name)) return goal.name
  }
  const match = /(?:存进|存入|存到|攒到|放进|放到)\s*[「“"]?([^「」“”"\s，,。.!！?？0-9]{1,20})[」”"]?/.exec(text)
  const candidate = match?.[1]?.trim()
  if (candidate && candidate !== '小金库' && candidate !== '金库') {
    return candidate
  }
  return undefined
}

function createVaultIntent(userId: number, text: string): PendingIntent {
  const fallback = findCategory(10)!
  const goalName = parseGoalName(userId, text)
  const remark = deriveRemark(text, fallback)
    .replace(/(?:存进|存入)小金库/g, '')
    .replace(/(?:存起来|攒起来)/g, '')
    .replace(/\s+/g, ' ')
    .trim()
  return {
    kind: 'vault',
    categoryId: fallback.id,
    recordDate: parseRecordDate(text),
    remark: remark || '小金库存入',
    sourceTag: vaultSourceTag(text),
    goalName,
  }
}

function respond(userId: number, payload: ChatPayload): ChatOutcome {
  const text = payload.message.trim()
  if (!text) {
    return {
      text: '想记点什么？告诉我“午饭食堂牛肉面16.5元”这样的描述就行。',
      recordCreated: false,
      vaultUpdated: false,
    }
  }

  const conversationKey = `${userId}:${payload.conversationId}`
  let amount = parseAmount(text)
  const pending = conversations.get(conversationKey)
  if (amount === null && pending) {
    const bare = /(\d+(?:\.\d{1,2})?)/.exec(text)
    if (bare?.[1]) {
      const value = Number(bare[1])
      if (Number.isFinite(value) && value > 0) amount = round2(value)
    }
  }

  if (amount === null && wantsSummary(text)) {
    return { text: describeSummary(userId, text), recordCreated: false, vaultUpdated: false }
  }
  if (amount === null && wantsRecent(text)) {
    return { text: describeRecent(userId), recordCreated: false, vaultUpdated: false }
  }

  if (amount === null) {
    if (pending?.kind === 'vault' || (pending === undefined && wantsVaultDeposit(text))) {
      const intent = pending ?? createVaultIntent(userId, text)
      conversations.set(conversationKey, intent)
      return { text: askForAmount(intent), recordCreated: false, vaultUpdated: false }
    }
    const intent = createIntent(text)
    if (intent.categoryId === 10 && !/花|买|吃|消费|支出/.test(text)) {
      conversations.delete(conversationKey)
      return {
        text: '我是 CountDiary 的校园记账搭子：可以一句话记消费（如“中午二食堂麻辣烫18.5元”），可以说“兼职赚了200”存进小金库，也能查本月花了多少、生活费还剩多少、最近几笔账单。试试对我说一句话吧～',
        recordCreated: false,
        vaultUpdated: false,
      }
    }
    conversations.set(conversationKey, intent)
    return { text: askForAmount(intent), recordCreated: false, vaultUpdated: false }
  }

  const vaultIntent = pending?.kind === 'vault'
    ? pending
    : pending === undefined && wantsVaultDeposit(text)
      ? createVaultIntent(userId, text)
      : undefined
  if (vaultIntent) {
    conversations.delete(conversationKey)
    const depositResult = createVaultDeposit(
      userId,
      amount,
      vaultIntent.sourceTag ?? '其他存入',
      vaultIntent.recordDate,
      vaultIntent.remark,
      vaultIntent.goalName ?? parseGoalName(userId, text),
    )
    if (depositResult.error || !depositResult.record) {
      return {
        text: depositResult.error ?? '小金库存入失败，请稍后重试。',
        recordCreated: false,
        vaultUpdated: false,
      }
    }
    return {
      text: replyForVaultDeposit(userId, depositResult.record),
      recordCreated: false,
      vaultUpdated: true,
      vaultRecordId: depositResult.record.id,
    }
  }

  const intent = pending ?? createIntent(text)
  conversations.delete(conversationKey)
  const created = createAiRecord(userId, intent, amount)
  return {
    text: replyForCreatedRecord(userId, created.record, created.category.name),
    recordCreated: true,
    vaultUpdated: false,
    recordId: created.record.id,
  }
}

async function wait(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException('Aborted', 'AbortError'))
      return
    }
    const timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, ms)
    const onAbort = () => {
      clearTimeout(timer)
      reject(new DOMException('Aborted', 'AbortError'))
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

function chunkText(text: string): string[] {
  const chunks: string[] = []
  let buffer = ''
  for (const char of text) {
    buffer += char
    if (buffer.length >= 9 || /[。！？\n]/.test(char)) {
      chunks.push(buffer)
      buffer = ''
    }
  }
  if (buffer) chunks.push(buffer)
  return chunks
}

function rollbackRecord(recordId: number): void {
  const db = getDb()
  db.records = db.records.filter((record) => record.id !== recordId)
  saveDb()
}

function rollbackVaultRecord(recordId: number): void {
  const db = getDb()
  db.vaultRecords = db.vaultRecords.filter((record) => record.id !== recordId)
  saveDb()
}

/** 模拟后端 SSE：先流式输出文本，记账成功后再补一帧 action_refresh */
export async function streamChat(
  payload: ChatPayload,
  handlers: AiStreamHandlers,
  signal?: AbortSignal,
): Promise<void> {
  const userId = parseMockToken(getToken())
  const user = userId === null ? undefined : getDb().users.find((item) => item.id === userId)
  if (userId === null || !user) {
    handlers.onError?.(new Error('登录状态已失效，请重新登录'))
    return
  }
  if (user.status === 0) {
    handlers.onError?.(new Error('该账号已被管理员禁用'))
    return
  }
  if (signal?.aborted) return

  let outcome: ChatOutcome | null = null
  let recordRefreshDelivered = false
  let vaultRefreshDelivered = false
  try {
    outcome = respond(userId, payload)
    for (const chunk of chunkText(outcome.text)) {
      await wait(18 + Math.floor(Math.random() * 28), signal)
      const event: AiStreamEvent = { type: 'text', content: chunk }
      handlers.onEvent?.(event)
      handlers.onText?.(chunk)
    }
    if (outcome.recordCreated) {
      await wait(120, signal)
      handlers.onEvent?.({ type: 'action_refresh', content: 'RECORD_CREATED' })
      handlers.onRefresh?.('RECORD_CREATED')
      recordRefreshDelivered = true
    }
    if (outcome.vaultUpdated) {
      await wait(120, signal)
      handlers.onEvent?.({ type: 'action_refresh', content: 'VAULT_UPDATED' })
      handlers.onRefresh?.('VAULT_UPDATED')
      vaultRefreshDelivered = true
    }
    handlers.onDone?.()
  } catch (error) {
    if (signal?.aborted) {
      if (outcome?.recordId !== undefined && !recordRefreshDelivered) rollbackRecord(outcome.recordId)
      if (outcome?.vaultRecordId !== undefined && !vaultRefreshDelivered) {
        rollbackVaultRecord(outcome.vaultRecordId)
      }
      return
    }
    handlers.onError?.(error instanceof Error ? error : new Error(String(error)))
  }
}

function buildDiagnosis(userId: number, month: string): string {
  const db = getDb()
  const overview = getOverview(db, userId, month)
  const budget = getBudgetOverview(db, userId, month)
  const heatmap = getHeatmap(db, userId, month)
  const ranking = getCategoryRanking(db, userId, monthBounds(month)?.start ?? `${month}-01`, monthBounds(month)?.end ?? `${month}-31`)
  const largest = getLargestExpense(db, userId, month)
  const previous = getOverview(db, userId, shiftMonth(month, -1))
  const daysWithData = heatmap.dailyList.filter((item) => item.amount > 0).length
  const avgDaily = daysWithData > 0 ? round2(overview.totalExpense / daysWithData) : 0
  const mom = previous.totalExpense > 0 ? round2(((overview.totalExpense - previous.totalExpense) / previous.totalExpense) * 100) : null
  const monthNumber = Number(month.slice(5, 7))

  const budgetLevel =
    budget.alertLevel === 'EXCEEDED'
      ? '已经超支，需要立刻收紧'
      : budget.alertLevel === 'WARNING'
        ? '接近上限，处于预警区'
        : budget.alertLevel === 'NORMAL'
          ? '整体可控'
          : '尚未设置预算'

  const rankingRows = ranking
    .slice(0, 5)
    .map(
      (item, index) =>
        `| ${index + 1} | ${item.categoryName} | ${money(item.totalAmount)} | ${item.expenseRatio.toFixed(2)}% | ${item.count} |`,
    )
    .join('\n')

  const topCategory = ranking[0]
  const advice: string[] = []
  if (budget.alertLevel === 'EXCEEDED' || budget.alertLevel === 'WARNING') {
    advice.push(`把每日可支配额度控制在 ${money(budget.dailyAvailable)} 元以内，优先削减非必要的零食与娱乐支出。`)
  } else if (budget.hasBudget) {
    advice.push('预算执行平稳，可以继续保持当前消费节奏。')
  } else {
    advice.push('建议先设置本月生活费额度，后续才能按天计算可用额度并触发超支预警。')
  }
  if (topCategory) {
    advice.push(`本月最大开销是「${topCategory.categoryName}」（${money(topCategory.totalAmount)} 元，占 ${topCategory.expenseRatio.toFixed(2)}%），可以每周给这一项设一个软上限。`)
  }
  if (heatmap.zeroExpenseDays > 0) {
    advice.push(`本月已有 ${heatmap.zeroExpenseDays} 天零消费，说明你有不错的自控力，继续保持“食堂 + 自带水杯”的组合。`)
  }
  if (largest) {
    advice.push(`最大单笔是 ${largest.categoryName} 的「${largest.record.remark || '一笔支出'}」${money(largest.record.amount)} 元，大额消费前先放购物车冷静 24 小时。`)
  }

  return `### ${month.slice(0, 4)}年${monthNumber}月消费诊断报告

#### 1. 整体健康度评估
本月累计支出 **${money(overview.totalExpense)} 元**，共 ${overview.expenseCount} 笔消费；本月生活费额度 ${money(overview.budgetAmount)} 元，剩余 ${money(overview.remainingBudget)} 元。
${
  budget.hasBudget
    ? `预算 ${money(budget.budgetAmount)} 元，已使用 ${budget.usageRate.toFixed(2)}%，剩余 ${money(budget.remainingAmount)} 元，${budgetLevel}。`
    : '本月尚未设置预算，无法评估预算执行率。'
}${mom === null ? '' : `\n与上月支出 ${money(previous.totalExpense)} 元相比，本月环比${mom >= 0 ? '上升' : '下降'} ${Math.abs(mom).toFixed(1)}%。`}

#### 2. 消费结构 Top 5
| 排名 | 分类 | 金额（元） | 占比 | 笔数 |
| --- | --- | --- | --- | --- |
${rankingRows || '| - | 暂无支出 | 0.00 | 0.00% | 0 |'}

#### 3. 消费节奏观察
- 有消费的天数：${daysWithData} 天，日均支出约 ${money(avgDaily)} 元。
- 零消费天数：${heatmap.zeroExpenseDays} 天。
${
  largest
    ? `- 最大单笔支出：${largest.record.recordDate} · ${largest.categoryName} · ${largest.record.remark || '未备注'} · ${money(largest.record.amount)} 元。`
    : '- 本月暂无单笔支出记录。'
}

#### 4. 下月行动建议
${advice.map((item) => `- ${item}`).join('\n')}

> 本报告由模拟 AI 依据 ${month} 的真实账单聚合生成${budget.hasBudget ? '，预算数据同步参与计算' : ''}。`
}

export function diagnose(request: MockRequest): MockResponse {
  const body = asBody(request.body)
  const month = asString(body.month)
  if (!parseMonth(month)) return failure('month 格式需为 YYYY-MM')

  const db = getDb()
  const forceRefresh = body.forceRefresh === true
  const existing = db.reports
    .filter((item) => item.userId === request.userId && item.targetMonth === month)
    .sort((a, b) => b.id - a.id)[0]

  if (!forceRefresh && existing && existing.createdAt.startsWith(todayStr())) {
    return success(toReport(existing))
  }

  const id = nextId('report')
  const report = {
    id,
    userId: request.userId,
    targetMonth: month,
    content: buildDiagnosis(request.userId, month),
    createdAt: formatDateTime(new Date()),
  }
  db.reports.push(report)
  saveDb()
  return success(toReport(report))
}

function toReport(report: { id: number; targetMonth: string; content: string; createdAt: string }): DiagnosisReport {
  return {
    reportId: report.id,
    targetMonth: report.targetMonth,
    content: report.content,
    createdAt: report.createdAt,
  }
}

export function latestDiagnosis(request: MockRequest): MockResponse {
  const month = request.query.get('month') ?? ''
  if (!parseMonth(month)) return failure('month 格式需为 YYYY-MM')
  const report = getDb()
    .reports.filter((item) => item.userId === request.userId && item.targetMonth === month)
    .sort((a, b) => b.id - a.id)[0]
  return success(report ? toReport(report) : null)
}

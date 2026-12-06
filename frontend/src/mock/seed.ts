import type { RecordSource, RecordType } from '@/types'
import { CATEGORY_SEED } from './category-data'
import type { MockDb, StoredBudget, StoredRecord, StoredTemplate, StoredVaultGoal, StoredVaultRecord } from './db'
import { DEMO_NICKNAME, DEMO_PASSWORD, DEMO_USER_ID, DEMO_USERNAME } from './constants'
import { formatDate, lastMonths, pad2, parseMonth, round2 } from './date'

interface ExpenseItem {
  categoryId: number
  remark: string
  amount: number
}

/** 大学生日常消费样本，金额贴近真实校园物价 */
const EXPENSE_ITEMS: ExpenseItem[] = [
  { categoryId: 1, remark: '一食堂牛肉面', amount: 16.5 },
  { categoryId: 1, remark: '二食堂麻辣烫', amount: 18.5 },
  { categoryId: 1, remark: '三食堂鸡腿饭', amount: 13 },
  { categoryId: 1, remark: '早餐豆浆油条', amount: 5.5 },
  { categoryId: 1, remark: '食堂自选餐', amount: 15 },
  { categoryId: 1, remark: '校外黄焖鸡米饭', amount: 17 },
  { categoryId: 1, remark: '和室友聚餐 AA', amount: 45 },
  { categoryId: 1, remark: '沙县小吃拌面扁肉', amount: 14 },
  { categoryId: 1, remark: '食堂打包盖饭', amount: 12.5 },
  { categoryId: 1, remark: '夜宵烤冷面', amount: 8 },
  { categoryId: 1, remark: '外卖麻辣香锅', amount: 26.8 },
  { categoryId: 2, remark: '蜜雪冰城柠檬水', amount: 4 },
  { categoryId: 2, remark: '瑞幸生椰拿铁', amount: 9.9 },
  { categoryId: 2, remark: '便利店薯片', amount: 6.5 },
  { categoryId: 2, remark: '超市酸奶', amount: 5.8 },
  { categoryId: 2, remark: '古茗奶茶', amount: 12 },
  { categoryId: 2, remark: '水果捞', amount: 15 },
  { categoryId: 2, remark: '可乐两瓶', amount: 7 },
  { categoryId: 2, remark: '便利店关东煮', amount: 11.5 },
  { categoryId: 3, remark: '地铁通勤', amount: 5 },
  { categoryId: 3, remark: '公交回学校', amount: 2 },
  { categoryId: 3, remark: '共享单车月卡', amount: 15 },
  { categoryId: 3, remark: '打车去高铁站', amount: 26.4 },
  { categoryId: 3, remark: '共享单车单次', amount: 1.5 },
  { categoryId: 3, remark: '高铁学生票回家', amount: 75 },
  { categoryId: 4, remark: '考研英语真题', amount: 39.8 },
  { categoryId: 4, remark: '打印课程资料', amount: 8.5 },
  { categoryId: 4, remark: '高数辅导书', amount: 32 },
  { categoryId: 4, remark: '中性笔和笔记本', amount: 12 },
  { categoryId: 4, remark: '网课资料拼单', amount: 25 },
  { categoryId: 5, remark: '洗衣液', amount: 19.9 },
  { categoryId: 5, remark: '抽纸一提', amount: 12.9 },
  { categoryId: 5, remark: '校园超市洗漱用品', amount: 26.5 },
  { categoryId: 5, remark: '宿舍矿泉水', amount: 9.9 },
  { categoryId: 5, remark: '雨伞', amount: 25 },
  { categoryId: 5, remark: '洗衣房充值', amount: 50 },
  { categoryId: 5, remark: '宿舍电费 AA', amount: 25 },
  { categoryId: 6, remark: '电影学生票', amount: 35 },
  { categoryId: 6, remark: '网吧两小时', amount: 20 },
  { categoryId: 6, remark: '视频会员月卡', amount: 15 },
  { categoryId: 6, remark: '剧本杀 AA', amount: 58 },
  { categoryId: 6, remark: '篮球场场地费', amount: 10 },
  { categoryId: 6, remark: '和同学打台球', amount: 18 },
  { categoryId: 7, remark: '换季卫衣', amount: 89 },
  { categoryId: 7, remark: '运动鞋', amount: 199 },
  { categoryId: 7, remark: '洗面奶', amount: 45 },
  { categoryId: 7, remark: '袜子三双', amount: 19.9 },
  { categoryId: 8, remark: '校医院挂号', amount: 10 },
  { categoryId: 8, remark: '感冒药', amount: 18.5 },
  { categoryId: 8, remark: '维生素片', amount: 39 },
  { categoryId: 8, remark: '创可贴和碘伏', amount: 12.5 },
  { categoryId: 9, remark: '室友生日礼物', amount: 68 },
  { categoryId: 9, remark: '社团聚餐 AA', amount: 50 },
  { categoryId: 9, remark: '同学生日红包', amount: 20 },
  { categoryId: 9, remark: '给爸妈买小礼物', amount: 88 },
  { categoryId: 10, remark: '快递超重费', amount: 8 },
  { categoryId: 10, remark: '代取快递', amount: 2 },
  { categoryId: 10, remark: '打印店装订', amount: 6 },
  { categoryId: 10, remark: '校园卡补办', amount: 20 },
]

/** 支出分类抽样权重，贴近学生真实开销结构 */
const EXPENSE_WEIGHTS: Array<[number, number]> = [
  [1, 30],
  [2, 14],
  [3, 10],
  [4, 7],
  [5, 9],
  [6, 7],
  [7, 3],
  [8, 2],
  [9, 4],
  [10, 4],
]

function mulberry32(seed: number): () => number {
  let state = seed >>> 0
  return () => {
    state = (state + 0x6d2b79f5) >>> 0
    let t = state
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function pickExpense(rng: () => number): ExpenseItem {
  const totalWeight = EXPENSE_WEIGHTS.reduce((sum, [, weight]) => sum + weight, 0)
  const roll = rng() * totalWeight
  let cursor = 0
  let categoryId = 1
  for (const [id, weight] of EXPENSE_WEIGHTS) {
    cursor += weight
    if (roll < cursor) {
      categoryId = id
      break
    }
  }
  const pool = EXPENSE_ITEMS.filter((item) => item.categoryId === categoryId)
  return pool[Math.floor(rng() * pool.length)] ?? EXPENSE_ITEMS[0]!
}

/** 依据“今天”生成最近 6 个月的大学生记账数据，当前月只生成到今天 */
export function createSeedDb(now: Date): MockDb {
  const months = lastMonths(6, now)
  const currentMonthKey = months[months.length - 1] ?? ''
  const currentDay = now.getDate()

  let recordSeq = 0
  const records: StoredRecord[] = []

  function addRecord(
    categoryId: number,
    type: RecordType,
    amount: number,
    recordDate: string,
    remark: string,
    source: RecordSource,
    time?: { hour: number; minute: number },
  ): void {
    recordSeq += 1
    const hour = time?.hour ?? 7 + Math.floor(Math.random() * 15)
    const minute = time?.minute ?? Math.floor(Math.random() * 60)
    records.push({
      id: recordSeq,
      userId: DEMO_USER_ID,
      categoryId,
      type,
      amount: round2(amount),
      recordDate,
      remark,
      source,
      createdAt: `${recordDate} ${pad2(hour)}:${pad2(minute)}:${pad2(Math.floor(Math.random() * 60))}`,
    })
  }

  months.forEach((month, monthIndex) => {
    const parsed = parseMonth(month)
    if (!parsed) return
    const isCurrentMonth = month === currentMonthKey
    const limitDay = isCurrentMonth ? currentDay : parsed.totalDays
    const rng = mulberry32(20261122 + monthIndex * 977)

    // ---- 固定支出模板生成（source=1） ----
    if (limitDay >= 1) {
      addRecord(5, 1, 30, `${month}-01`, '[固定支出] 校园网月租 联通校园宽带', 1, { hour: 8, minute: 0 })
    }
    if (limitDay >= 5) {
      addRecord(5, 1, 39, `${month}-05`, '[固定支出] 手机话费套餐 校园套餐 100G', 1, { hour: 8, minute: 0 })
    }

    // ---- 支出：随机 46-57 笔，并刻意留出 4-6 个零消费日 ----
    const zeroDayCandidates: number[] = []
    for (let day = 7; day <= limitDay; day += 1) zeroDayCandidates.push(day)
    const zeroDayCount = Math.min(zeroDayCandidates.length, 4 + Math.floor(rng() * 3))
    const zeroDays = new Set<number>()
    while (zeroDays.size < zeroDayCount && zeroDayCandidates.length > 0) {
      const index = Math.floor(rng() * zeroDayCandidates.length)
      const [day] = zeroDayCandidates.splice(index, 1)
      if (day !== undefined) zeroDays.add(day)
    }

    const spendableDays: number[] = []
    for (let day = 1; day <= limitDay; day += 1) {
      if (!zeroDays.has(day)) spendableDays.push(day)
    }
    const targetExpenseCount = 46 + Math.floor(rng() * 12)
    const expenseCount = Math.min(targetExpenseCount, Math.max(3, spendableDays.length * 3))
    for (let i = 0; i < expenseCount; i += 1) {
      const day = spendableDays[Math.floor(rng() * spendableDays.length)] ?? 1
      const item = pickExpense(rng)
      addRecord(item.categoryId, 1, item.amount, `${month}-${pad2(day)}`, item.remark, 0)
    }
  })

  const templates: StoredTemplate[] = [
    {
      id: 1,
      userId: DEMO_USER_ID,
      categoryId: 5,
      title: '校园网月租',
      amount: 30,
      billingDay: 1,
      autoGenerate: 1,
      lastGeneratedMonth: currentMonthKey,
      remark: '联通校园宽带',
    },
    {
      id: 2,
      userId: DEMO_USER_ID,
      categoryId: 5,
      title: '手机话费套餐',
      amount: 39,
      billingDay: 5,
      autoGenerate: 1,
      lastGeneratedMonth: currentMonthKey,
      remark: '校园套餐 100G',
    },
    {
      id: 3,
      userId: DEMO_USER_ID,
      categoryId: 6,
      title: '视频会员月卡',
      amount: 15,
      billingDay: 18,
      autoGenerate: 0,
      lastGeneratedMonth: null,
      remark: '和室友拼车',
    },
    {
      id: 4,
      userId: DEMO_USER_ID,
      categoryId: 5,
      title: '洗衣卡充值',
      amount: 50,
      billingDay: 20,
      autoGenerate: 0,
      lastGeneratedMonth: null,
      remark: '宿舍楼下洗衣房',
    },
  ]

  // 按相对当前月的偏移设置预算：偏移 2 的月份刻意留空，用于验证“未设置预算”状态
  const budgetByOffset: Record<number, number> = { 0: 1500, 1: 1700, 3: 2000, 4: 1600, 5: 1800 }
  const budgets: StoredBudget[] = []
  let budgetSeq = 0
  months.forEach((month, index) => {
    const offset = months.length - 1 - index
    const amount = budgetByOffset[offset]
    if (amount === undefined) return
    budgetSeq += 1
    budgets.push({ id: budgetSeq, userId: DEMO_USER_ID, targetMonth: month, amount })
  })

  const createdAt = `${formatDate(new Date(now.getFullYear(), now.getMonth(), now.getDate() - 90))} 10:00:00`

  // 多目标小金库演示：三个目标分别攒钱，历史流水全部挂在目标上
  const vaultGoals: StoredVaultGoal[] = [
    {
      id: 1,
      userId: DEMO_USER_ID,
      name: '买 iPad',
      targetAmount: 5000,
      icon: '📱',
      color: '#5C7CFA',
      sortOrder: 0,
      status: 1,
      createdAt,
      updatedAt: createdAt,
    },
    {
      id: 2,
      userId: DEMO_USER_ID,
      name: '旅行基金',
      targetAmount: 3000,
      icon: '✈️',
      color: '#20C997',
      sortOrder: 1,
      status: 1,
      createdAt,
      updatedAt: createdAt,
    },
    {
      id: 3,
      userId: DEMO_USER_ID,
      name: '应急金',
      targetAmount: 2000,
      icon: '🛟',
      color: '#FCC419',
      sortOrder: 2,
      status: 1,
      createdAt,
      updatedAt: createdAt,
    },
  ]
  const vaultRecords: StoredVaultRecord[] = []
  let vaultSeq = 0
  function addVaultRecord(
    goalId: number,
    type: 1 | 2,
    sourceTag: StoredVaultRecord['sourceTag'],
    amount: number,
    month: string,
    day: number,
    remark: string,
  ): void {
    vaultSeq += 1
    const date = `${month}-${pad2(Math.min(day, 28))}`
    vaultRecords.push({
      id: vaultSeq,
      userId: DEMO_USER_ID,
      goalId,
      type,
      sourceTag,
      amount: round2(amount),
      recordDate: date,
      transferMonth: null,
      remark,
      createdAt: `${date} 20:00:00`,
    })
  }
  const olderMonth = months[months.length - 4] ?? currentMonthKey
  const lastMonthKey = months[months.length - 2] ?? currentMonthKey
  addVaultRecord(1, 1, '兼职奖学金', 800, olderMonth, 20, '校级奖学金')
  addVaultRecord(1, 1, '兼职奖学金', 300, currentMonthKey, 1, '周末家教')
  addVaultRecord(2, 1, '红包回血', 200, lastMonthKey, 14, '生日红包')
  addVaultRecord(2, 1, '兼职奖学金', 300, lastMonthKey, 10, '周末家教')
  addVaultRecord(3, 1, '其他存入', 35, lastMonthKey, 25, '闲鱼卖旧教材')

  return {
    version: 3,
    seedMonth: currentMonthKey,
    categories: CATEGORY_SEED.map((item) => ({ ...item })),
    users: [
      {
        id: DEMO_USER_ID,
        username: DEMO_USERNAME,
        password: DEMO_PASSWORD,
        nickname: DEMO_NICKNAME,
        role: 0,
        status: 1,
        lastActiveAt: `${formatDate(new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1))} 20:30:00`,
        activeDays: 32,
        streakDays: 12,
        vaultGoal: 3000,
        createdAt,
      },
    ],
    records,
    vaultGoals,
    vaultRecords,
    budgets,
    templates,
    reports: [],
    seq: {
      user: DEMO_USER_ID,
      record: recordSeq,
      goal: 3,
      vault: vaultSeq,
      budget: budgetSeq,
      template: templates.length,
      report: 0,
    },
  }
}

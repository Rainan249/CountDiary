/** 小金库流水类型：1-存入，2-取出/心愿兑换 */
export type VaultRecordType = 1 | 2

/** 存入来源标签 */
export type VaultDepositTag = '兼职奖学金' | '月末结余转入' | '红包回血' | '其他存入'

/** 取出来源标签 */
export type VaultWithdrawTag = '心愿支取'

export type VaultSourceTag = VaultDepositTag | VaultWithdrawTag | (string & {})

/** 目标状态：1-进行中，2-已归档 */
export type VaultGoalStatus = 1 | 2

/** 心愿目标（每个目标对应独立子账本） */
export interface VaultGoal {
  id: number
  name: string
  /** 目标金额，两位小数 */
  targetAmount: number
  /** 该目标已攒余额（存入 - 取出） */
  balance: number
  /** 完成百分比，可超过 100 */
  progressRate: number
  /** 距离目标还差多少，已达成时为 0 */
  remaining: number
  /** 该目标下的流水笔数 */
  recordCount: number
  icon: string | null
  color: string | null
  status: VaultGoalStatus
}

/** 小金库流水项 */
export interface VaultRecordItem {
  id: number
  goalId: number
  goalName: string
  type: VaultRecordType
  sourceTag: VaultSourceTag
  /** 金额，两位小数 */
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  remark: string
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

/** 小金库概览（多目标合计口径） */
export interface VaultSummary {
  /** 所有目标余额合计 */
  totalBalance: number
  /** 所有目标金额合计 */
  goalAmount: number
  /** 合计进度百分比，可超过 100 */
  progressRate: number
  /** 上月 YYYY-MM */
  lastMonth: string
  /** 上月未转入的生活费结余，已转入或无结余为 0 */
  lastMonthSurplus: number
  /** 目标总览 */
  goals: VaultGoal[]
  /** 跨目标近期流水 */
  records: VaultRecordItem[]
}

/** 新增小金库流水入参 */
export interface VaultRecordPayload {
  /** 必填，流水归属的目标 */
  goalId: number
  type: VaultRecordType
  sourceTag: VaultSourceTag
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  remark?: string
}

/** 新建心愿目标入参 */
export interface VaultGoalPayload {
  name: string
  targetAmount: number
  icon?: string
  color?: string
}

/** 更新心愿目标入参 */
export interface VaultGoalUpdatePayload {
  name?: string
  targetAmount?: number
  icon?: string
  color?: string
  status?: VaultGoalStatus
}

/** 一键转入结余入参 */
export interface VaultTransferPayload {
  /** YYYY-MM，默认上月 */
  month?: string
  /** 转入的目标，缺省后端选择第一个进行中的目标 */
  goalId?: number
}

/** 一键转入结余结果 */
export interface VaultTransferResult {
  recordId: number
  month: string
  amount: number
}

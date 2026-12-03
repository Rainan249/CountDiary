/** 小金库流水类型：1-存入，2-取出/心愿兑换 */
export type VaultRecordType = 1 | 2

/** 存入来源标签 */
export type VaultDepositTag = '兼职奖学金' | '月末结余转入' | '红包回血' | '其他存入'

/** 取出来源标签 */
export type VaultWithdrawTag = '心愿支取'

export type VaultSourceTag = VaultDepositTag | VaultWithdrawTag

/** 小金库流水项 */
export interface VaultRecordItem {
  id: number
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

/** 小金库概览 */
export interface VaultSummary {
  /** 存入总额 - 取出总额 */
  totalBalance: number
  /** 心愿目标金额 */
  goalAmount: number
  /** 完成百分比，可超过 100 */
  progressRate: number
  /** 上月 YYYY-MM */
  lastMonth: string
  /** 上月未转入的生活费结余，已转入或无结余为 0 */
  lastMonthSurplus: number
  records: VaultRecordItem[]
}

/** 新增小金库流水入参 */
export interface VaultRecordPayload {
  type: VaultRecordType
  sourceTag: VaultSourceTag
  amount: number
  /** YYYY-MM-DD */
  recordDate: string
  remark?: string
}

/** 设置心愿目标入参 */
export interface VaultGoalPayload {
  goalAmount: number
}

/** 一键转入结余入参 */
export interface VaultTransferPayload {
  /** YYYY-MM，默认上月 */
  month?: string
}

/** 一键转入结余结果 */
export interface VaultTransferResult {
  recordId: number
  month: string
  amount: number
}

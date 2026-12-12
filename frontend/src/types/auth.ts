/** 0-普通用户，1-管理员 */
export type UserRole = 0 | 1

/** 用户注册入参 */
export interface RegisterPayload {
  username: string
  password: string
  nickname: string
}

export interface RegisterResult {
  userId: number
}

/** 用户登录入参 */
export interface LoginPayload {
  username: string
  password: string
}

export interface LoginResult {
  token: string
  userId: number
  username: string
  nickname: string
  role: UserRole
  defaultPassword?: boolean
}

/** 当前用户信息（GET /user/me） */
export interface UserInfo {
  id: number
  username: string
  nickname: string
  role: UserRole
  status: 0 | 1
  /** 累计活跃天数 */
  activeDays: number
  /** 连续记账天数 */
  streakDays: number
  /** YYYY-MM-DD HH:mm:ss，从未活跃时为 null */
  lastActiveAt: string | null
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

/** 修改当前用户资料（PUT /user/profile） */
export interface UpdateProfilePayload {
  nickname: string
}

export interface UserNotice {
  id: number
  content: string
  isRead?: 0 | 1
  createdAt: string
}

/** 修改密码入参 */
export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

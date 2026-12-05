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
}

/** 当前用户信息（GET /user/me） */
export interface UserInfo {
  id: number
  username: string
  nickname: string
  role: UserRole
  /** YYYY-MM-DD HH:mm:ss */
  createdAt: string
}

/** 修改密码入参 */
export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

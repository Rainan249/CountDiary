import type {
  ChangePasswordPayload,
  LoginPayload,
  LoginResult,
  RegisterPayload,
  RegisterResult,
  UpdateProfilePayload,
  UserAchievements,
  UserInfo,
  UserNotice,
} from '@/types'
import { request } from './request'

export function register(payload: RegisterPayload): Promise<RegisterResult> {
  return request<RegisterResult>({ url: '/auth/register', method: 'post', data: payload })
}

export function login(payload: LoginPayload): Promise<LoginResult> {
  return request<LoginResult>({ url: '/auth/login', method: 'post', data: payload })
}

export function getMe(): Promise<UserInfo> {
  return request<UserInfo>({ url: '/user/me', method: 'get' })
}

export function getAchievements(): Promise<UserAchievements> {
  return request<UserAchievements>({ url: '/user/achievements', method: 'get' })
}

export function changePassword(payload: ChangePasswordPayload): Promise<null> {
  return request<null>({ url: '/user/password', method: 'put', data: payload })
}

export function updateProfile(payload: UpdateProfilePayload): Promise<UserInfo> {
  return request<UserInfo>({ url: '/user/profile', method: 'put', data: payload })
}

/** 安全退出：使该用户已签发的全部 token 立即失效 */
export function logout(): Promise<null> {
  return request<null>({ url: '/auth/logout', method: 'post' })
}

export function getAllNotices(): Promise<UserNotice[]> {
  return request<UserNotice[]>({ url: '/user/notices', method: 'get' })
}

export function getUnreadNotices(): Promise<UserNotice[]> {
  return request<UserNotice[]>({ url: '/user/notices/unread', method: 'get' })
}

export function ackNotices(): Promise<null> {
  return request<null>({ url: '/user/notices/ack', method: 'post' })
}

export function deleteNotice(id: number): Promise<null> {
  return request<null>({ url: `/user/notices/${id}`, method: 'delete' })
}

export const authApi = {
  register,
  login,
  logout,
  getMe,
  getAchievements,
  changePassword,
  updateProfile,
  getAllNotices,
  getUnreadNotices,
  ackNotices,
  deleteNotice,
}


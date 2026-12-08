import { get, mutate } from './resources'

export type Role = 'ADMIN' | 'OPS' | 'FARMER' | 'REGULATOR'
export interface UserInfo {
  id: number
  username: string
  realName: string
  role: Role
  plotIds: number[]
  permissions: string[]
}

interface Captcha {
  captchaId: string
  imageBase64: string
  expiresIn: number
}

interface Session {
  token: string
  expiresIn: number
  userInfo: UserInfo
}

export const authApi = {
  captcha: () => get<Captcha>('/auth/captcha'),
  login: (data: { username: string; password: string; captchaId: string; captchaCode: string }) =>
    mutate<Session>('post', '/auth/login', data),
  me: () => get<UserInfo>('/auth/me'),
  logout: () => mutate('post', '/auth/logout'),
  password: (oldPassword: string, newPassword: string) =>
    mutate('put', '/auth/password', { oldPassword, newPassword }),
}

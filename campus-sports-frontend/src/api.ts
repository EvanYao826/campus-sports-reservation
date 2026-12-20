import { defineStore } from 'pinia'
import { ElMessage } from 'element-plus'

interface User { id: string; username: string; role: 'STUDENT' | 'ADMIN' | 'VENUE_MANAGER' }
interface SessionData { user: User | null; csrf: string; profileRequired: boolean; demoCodes: boolean; demoCheckin: boolean; demoPayment:boolean; now:string }
export interface Venue {
  reviews?: {average:number; total:number}
  id: number; name: string; location: string; sport: string; image: string; indoor: boolean
  availability?: string; description: string; hours: string[]; status: string; price: number | null
  checkinRadius?:number; checkinRevision:number; hasCheckinStaff?:boolean
  advanceDays: number; minMinutes: number; maxMinutes: number; paymentMinutes: number; cancelMinutes: number
}
export interface Slot { start: string; end: string; amount: number; reason: string | null }
export interface Order {
  reservationNo: string; paymentNo?: string; name: string; image: string; start: string; endTime: string
  amount?: number; status: string; paymentStatus?: string; expireTime?: string
  cancelMinutes: number; refundNo?: string; student: string; location: string
  refundStatus?: string; refundAmount?: number; refundedAt?: string; cancelReason?: string
  checkinDeadline: string; checkinTime?: string; checkinMethod?: 'LOCATION'|'MANUAL'; checkinRadius?: number; rating?: number; reviewContent?: string; visibility?: string
}

export const useSession = defineStore('session', {
  state: () => ({
    adminPortal: false, user: null as User | null, csrf: '', ready: false, expired: false, offline: false,
    profileRequired: false, demoCodes: false, demoCheckin: false, demoPayment:false,
    auth: null as { hint: string; next: string; registering: boolean } | null,
    unread: 0, offset: 0
  }),
  getters: { staff: s => !!s.user && s.user.role !== 'STUDENT' },
  actions: {
    prompt(hint = '请使用学生账号登录', next = '', registering = false) {
      this.auth = {hint, next, registering}
    },
    async refresh() {
      const portal = this.adminPortal
      const data = await api<SessionData>('/auth/session')
      if (portal !== this.adminPortal) return
      this.user = data.user
      this.csrf = data.csrf
      this.profileRequired = data.profileRequired
      this.demoCodes = data.demoCodes
      this.offset=localTime(data.now)-Date.now()
      this.demoPayment=data.demoPayment
      this.demoCheckin = data.demoCheckin === true
      if (data.profileRequired && !this.auth) this.prompt()
      this.ready = true
      this.expired = false
    }
  }
})

export class ApiError extends Error {
  constructor(readonly status:number, message:string, readonly conflicts?:{name:string;startTime:string;endTime:string}[]) { super(message) }
}

export async function api<T>(path: string, body?: object, method = body ? 'POST' : 'GET', signal?:AbortSignal): Promise<T> {
  const session = useSession()
  const adminPortal = session.adminPortal
  const endpoint = adminPortal && path.startsWith('/auth/') ? '/admin' + path : path
  const form = body instanceof URLSearchParams
  const headers = new Headers()
  if (method !== 'GET') {
    headers.set('X-CSRF-TOKEN', session.csrf)
    if (!(body instanceof FormData)) {
      headers.set('Content-Type', form ? 'application/x-www-form-urlencoded' : 'application/json')
    }
  }
  const result = await fetch('/api' + endpoint, {
    method, headers, signal,
    body: body instanceof FormData ? body : form ? body.toString() : JSON.stringify(body)
  })
  if (adminPortal !== session.adminPortal) throw Error('已切换登录入口')
  if (!result.ok) {
    if (result.status === 401 && path === '/auth/login') throw Error(adminPortal ? '请检查管理账号和密码' : '请检查学生账号和密码')
    if (result.status === 401 || result.status === 403) {
      if (path !== '/auth/session') await session.refresh()
      if (session.profileRequired) throw Error('请先完成个人资料')
      if (!session.user) session.expired = true
      throw new ApiError(result.status, session.user ? '无操作权限，请刷新重试' : '请重新登录后继续')
    }
    const data = await result.json().catch(() => null)
    throw new ApiError(result.status, data?.message || '操作未完成，请稍后重试', data?.conflicts)
  }
  return result.headers.get('content-type')?.includes('application/json') ? result.json() : undefined as T
}

export function fail(e: unknown) {
  ElMessage.error(e instanceof Error && !(e instanceof TypeError) ? e.message : '暂时无法连接服务，请重试')
}
export const venueImage = (image:string) => image.startsWith('upload-')
  ? '/api/venue-photos/' + encodeURIComponent(image)
  : '/images/' + image + '.webp'
export const hour = (value: string) => value.slice(11,16)
export const yuan = (price: number | null) => price === null ? '未定价' : price ? '¥' + Number(price.toFixed(2)) : '免费'
export const localTime = (stamp: string) => Date.parse(stamp.slice(0,19) + '+08:00')
export const statusLabel: Record<string,string> = {
  PENDING_PAYMENT:'待支付', CONFIRMED:'已预约', CANCELLED:'已取消', EXPIRED:'已超时', COMPLETED:'已完成', NO_SHOW:'已爽约', ARCHIVED:'已归档'
}

export const refundLabels:Record<string,string>={SUCCESS:'已全额退款',PENDING:'退款处理中',FAILED:'退款失败，待处理'}

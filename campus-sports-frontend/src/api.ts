import { defineStore } from 'pinia'
import { ElMessage } from 'element-plus'

interface User { id: number; name: string; username: string; role: 'STUDENT' | 'ADMIN' | 'VENUE_MANAGER' }
export interface Venue {
  id: number; name: string; location: string; sport: string; image: string; indoor: boolean
  description: string; opens: string; closes: string; status: string; price: number
}
export interface Slot { start: string; end: string; amount: number; reason: string | null }
export interface Order {
  reservationNo: string; paymentNo?: string; name: string; image: string; start: string; endTime: string
  amount?: number; status: string; paymentStatus?: string; expireTime?: string
  refundNo?: string; student: string; location: string
}

export const useSession = defineStore('session', {
  state: () => ({
    user: null as User | null, csrf: '', ready: false, auth: false, registering: false,
    next: '', offset: 0
  }),
  getters: { staff: s => !!s.user && s.user.role !== 'STUDENT' },
  actions: {
    async refresh() {
      const data = await api<{user: User | null; csrf: string}>('/auth/session')
      this.user = data.user
      this.csrf = data.csrf
    },
    login(next = '', register = false) {
      this.next = next
      this.registering = register
      this.auth = true
    }
  }
})

export async function api<T>(path: string, body?: object, method = body ? 'POST' : 'GET'): Promise<T> {
  const session = useSession()
  const form = body instanceof URLSearchParams
  const result = await fetch('/api' + path, {
    method, headers: body ? { 'X-CSRF-TOKEN': session.csrf,
      'Content-Type': form ? 'application/x-www-form-urlencoded' : 'application/json' } : {},
    body: form ? body.toString() : JSON.stringify(body)
  })
  if (!result.ok) {
    if (result.status === 401 && path === '/auth/login') throw Error('账号或密码错误')
    if (result.status === 401 || result.status === 403) {
      if (path !== '/auth/session') await session.refresh()
      if (!session.user) session.login()
      throw Error(session.user ? '无操作权限，请刷新重试' : '请重新登录后继续')
    }
    const data = await result.json().catch(() => null)
    throw Error(data?.message || '操作未完成，请稍后重试')
  }
  return result.headers.get('content-type')?.includes('application/json') ? result.json() : undefined as T
}

export function fail(e: unknown) {
  ElMessage.error(e instanceof Error && !(e instanceof TypeError) ? e.message : '暂时无法连接服务，请重试')
}
export const hour = (value: string) => value.slice(11,16)
export const yuan = (price: number) => price ? '¥' + Number(price.toFixed(2)) : '免费'
export const localTime = (stamp: string) => Date.parse(stamp.slice(0,19) + '+08:00')
export const statusLabel: Record<string,string> = {
  PENDING_PAYMENT:'待支付', CONFIRMED:'已预约', CANCELLED:'已取消', EXPIRED:'已超时', COMPLETED:'已完成', NO_SHOW:'已爽约'
}

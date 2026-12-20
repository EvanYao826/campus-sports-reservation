import { hour, localTime, useSession } from './api'
import { onUnmounted, ref } from 'vue'

export const sports = ['篮球', '羽毛球', '网球', '乒乓球', '跑步', '其他']
export const reviewLabels = { PENDING: '待审核', REJECTED: '已驳回', APPROVED: '已通过', CANCELLED:'已取消' }
export interface Proposal {
  title: string; sport: string; organizer: string; location: string
  startTime: string; endTime: string; capacity: number; description: string
}
export interface Activity extends Proposal {
  leader: string; changeReason:string|null; revision:number
  id: number; status: keyof typeof reviewLabels; count: number; mine: boolean; joined: boolean
  applicantName: string | null; reviewReason: string | null; createdAt: string; reviewedAt: string | null
}
const images: Record<string,string> = { 篮球:'basketball', 羽毛球:'badminton', 网球:'tennis', 乒乓球:'pingpong' }
export const cover = (sport: string) => '/images/' + (images[sport] || 'campus') + '.webp'
export const stamp = (s: string) => s.slice(0,16).replace('T',' ')
export function schedule(a: Activity, includeDate = true) {
  const start = includeDate ? stamp(a.startTime) : hour(a.startTime)
  return start + ' – ' + (a.startTime.slice(0,10) === a.endTime.slice(0,10) ? hour(a.endTime) : stamp(a.endTime))
}
export function useActivityClock() {
  const session = useSession()
  const now = ref(Date.now())
  const timer = setInterval(() => now.value = Date.now(), 10000)
  onUnmounted(() => clearInterval(timer))
  const started = (a: Activity) => localTime(a.startTime) <= now.value + session.offset
  function state(a: Activity) {
    if (a.status !== 'APPROVED') return reviewLabels[a.status]
    if (started(a)) return localTime(a.endTime) <= now.value + session.offset ? '已结束' : '进行中'
    return a.joined ? '已报名' : a.count >= a.capacity ? '已满员' : '报名中'
  }
  return { started, state }
}

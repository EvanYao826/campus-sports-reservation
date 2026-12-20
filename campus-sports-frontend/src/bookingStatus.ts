import { localTime, statusLabel, type Order } from './api'

export const bookingLabels:Record<string,string> = {
  ...statusLabel, CHECKIN_DUE:'待签到', CHECKIN_LATE:'待补签', CHECKED_IN:'已签到', VERIFY:'场馆核实中'
}
export function bookingStatus(o:Order,time:number) {
  if (o.status!=='CONFIRMED') return o.status
  if (o.checkinTime) return 'CHECKED_IN'
  if (localTime(o.endTime)<=time) return 'VERIFY'
  if (localTime(o.checkinDeadline || o.endTime)<=time) return 'CHECKIN_LATE'
  return localTime(o.start)-time<=15*60000 ? 'CHECKIN_DUE' : 'CONFIRMED'
}
export function windowLabel(o:Order) {
  const start=new Date(Date.parse(o.start+'Z')-15*60000).toISOString()
  const prefix=start.slice(0,10)===o.start.slice(0,10)?'':'前一天 '
  return prefix+start.slice(11,16)+' – '+(o.checkinDeadline || o.endTime).slice(11,16)
}
export function category(o:Order,time:number) {
  switch (bookingStatus(o,time)) {
    case 'PENDING_PAYMENT': return '待支付'
    case 'CONFIRMED': case 'CHECKIN_DUE': case 'CHECKIN_LATE': return '待签到'
    case 'CHECKED_IN': return '进行中'
    default: return '历史订单'
  }
}

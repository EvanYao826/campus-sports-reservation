import { statusLabel } from './api'

export interface OrderRow {
  reservationNo:string; name:string; location?:string; image:string; student:string; username:string
  startTime:string; endTime:string; status:string; createdAt:string; cancelReason?:string
  expireTime?:string; amount?:number; paymentNo?:string; paymentStatus?:string
  paymentCreatedAt?:string; paidAt?:string; refundNo?:string; refundStatus?:string
  refundAmount?:number; refundCreatedAt?:string; refundedAt?:string; refundReason?:string
  checkinTime?:string; checkinMethod?:string; distanceMeters?:number; attendance?:string
}
export interface OrderDetail {
  order:OrderRow
  payments?:{paymentNo:string; amount:number; status:string; createdAt?:string; paidAt?:string; updatedAt?:string}[]
  events:{action:string; actor:string|null; reason?:string; occurredAt:string}[]
  canCancel:boolean; canRetry:boolean; demo:boolean; canManageAttendance:boolean
}
export const payments:Record<string,string> = {
  PENDING:'待支付', SUCCESS:'已支付', FAILED:'支付失败', CLOSED:'已关闭', REFUNDING:'退款中', REFUNDED:'已退款'
}
export const refunds:Record<string,string> = { PENDING:'待处理', FAILED:'退款失败', SUCCESS:'已退款' }
export const actions:Record<string,string> = {
  CHECKED_IN:'人工登记签到', LOCATION_CHECKIN:'学生定位签到', COMPLETED:'场次结束，自动完成', VERIFIED_ATTENDED:'核实已到场，完成预约',
  CORRECTED_COMPLETED:'爽约更正为已完成', CORRECTED_NO_SHOW:'已完成更正为爽约',
  NO_SHOW:'核实未到场，标记爽约', REVIEWED:'提交评价',
  CREATED:'提交预约', PAID:'支付成功', PAYMENT_FAILED:'支付失败，生成新支付单', EXPIRED:'支付超时，释放时段',
  CANCELLED:'学生取消', ADMIN_CANCELLED:'管理员取消', MAINTENANCE_CANCELLED:'场地维护取消', REFUND_REQUESTED:'登记全额退款',
  NO_REFUND:'保留原收款，不退款', REFUND_FAILED:'模拟退款失败', REFUNDED:'全额退款成功', REFUND_RETRIED:'重试退款成功'
}
export const orderLabels:Record<string,string> = {
  ...statusLabel, CHECKIN_DUE:'待签到', CHECKIN_LATE:'待补签', IN_USE:'正在使用', CHECKED_IN:'已签到', VERIFY:'漏签待核实'
}
export const views = {
  orders:{title:'预约订单', number:'预约号', date:'使用日期', labels:{...orderLabels,VALID:'有效预约（含各阶段）'} as Record<string,string>,
    state:'预约状态', time:'使用时段', extra:'下单时间', amount:'订单金额', empty:'暂无预约订单'},
  payments:{title:'支付记录', number:'支付单号', date:'支付单创建日期', labels:{...payments,RECEIVED:'按收款日统计'} as Record<string,string>,
    state:'支付状态', time:'支付单时间', extra:'收款时间', amount:'支付金额', empty:'暂无支付记录'},
  refunds:{title:'退款记录', number:'退款单号', date:'退款登记日期', labels:{...refunds,OVERDUE:'待处理满 15 分钟或时间未知',RETURNED:'按到账日统计'} as Record<string,string>,
    state:'退款状态', time:'退款登记', extra:'到账时间', amount:'退款金额', empty:'暂无退款记录'}
}
export const stamp = (time?:string) => time ? time.replace('T',' ').slice(0,19) : '未记录'
export const price = (amount:number) => amount === 0 ? '免费' : '¥'+amount.toFixed(2)

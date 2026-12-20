import { ElMessage } from 'element-plus'
import { api, type Order, useSession } from './api'
import { currentPosition } from './location'
import { bookingStatus } from './bookingStatus'

export async function signIn(order:Order, active:()=>boolean) {
  const session=useSession()
  const position=await currentPosition()
  if (!active()) return
  if (bookingStatus(order,Date.now()+session.offset)!=='CHECKIN_DUE') {
    throw Error('签到时段已变化，请刷新订单')
  }
  const coarse=order.checkinRadius!=null && position.accuracy>order.checkinRadius
  if (coarse && !session.demoCheckin) {
    throw Error(`定位精度不足（约 ${Math.ceil(position.accuracy)} 米，要求 ${order.checkinRadius} 米以内），请开启精确定位后重试`)
  }
  const receipt=await api<Pick<Order,'checkinTime'|'checkinMethod'>>('/reservations/'+order.reservationNo+'/checkin',position,'PUT')
  if (!active()) return
  ElMessage.success(coarse && receipt.checkinMethod==='LOCATION'
    ? '已签到。定位精度较低，演示环境已按距离核验'
    : '已签到，场次结束后自动完成')
  return receipt
}

export function checkinError(e:unknown) {
  return e instanceof Error && !(e instanceof TypeError) ? e.message : '网络异常，请刷新确认签到结果'
}

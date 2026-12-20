// 请在隔离的演示环境运行，测试账号和订单会写入数据库。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import { login } from './client.mjs'
const stamp = Date.now()
const [a,b,manager,admin] = await Promise.all([login('a'+stamp,true),login('b'+stamp,true),login('manager'),login('admin')])
assert.equal((await manager('admin/venues')).length,1)
assert.equal((await admin('admin/venues')).length,4)
await manager('admin/venues/2/opening',{open:false},403,'PUT')
await a('admin/reservations',undefined,401)
await admin('admin/venues/2/opening',{},400,'PUT')
await admin('admin/venues/999999/opening',{open:true},404,'PUT')
const today=(await a('venues')).now.slice(0,10)
const day=new Date(Date.parse(today)+7*86400000).toISOString().slice(0,10)
const courts=(await a('venues')).items
const book=(venueId,hour,expectedAmount=0)=>({...locationOf(courts.find(v=>v.id===venueId)),venueId,start:day+'T'+hour+':00:00',minutes:60,expectedAmount})
const cancel=(user,no,expected=200)=>user('reservations/'+no+'/cancel',{expectedStatus:'CONFIRMED'},expected,'PUT')
const orders=user=>user('reservations/my')
const find=async(user,no)=>(await orders(user)).find(o=>o.reservationNo===no)
const race=async(left,right)=>{
  const results=await Promise.allSettled([left(),right()])
  const ok=results.filter(r=>r.status==='fulfilled')
  assert.equal(ok.length,1,JSON.stringify(results.map(r=>r.reason?.message)))
  assert.match(results.find(r=>r.status==='rejected').reason.message,/reservations 409/)
  return [ok[0].value.reservationNo,results[0].status==='fulfilled']
}
// 关闭场地后，仍持有旧时段的学生也不能提交预约。
await admin('admin/venues/2/opening',{open:false},200,'PUT')
try {
  await a('reservations',book(2,10),409)
} finally {
  await admin('admin/venues/2/opening',{open:true},200,'PUT')
}
const [no,first]=await race(()=>a('reservations',book(2,10),201),()=>b('reservations',book(2,10),201))
const winner=first?a:b
assert.equal((await find(winner,no)).status,'CONFIRMED')
await cancel(first?b:a,no,404)
await cancel(winner,no)
const [cross]=await race(()=>a('reservations',book(2,11),201),()=>a('reservations',book(4,11),201))
await cancel(a,cross)
const x=await a('reservations',book(2,10),201),y=await a('reservations',book(2,12),201)
await a('reservations',book(2,11),409)
await cancel(a,x.reservationNo)
await cancel(a,y.reservationNo)
await a('reservations',book(1,14),409)
const cancelled=await a('reservations',book(1,14,15),201)
const oldPayment=(await find(a,cancelled.reservationNo)).paymentNo
await a('reservations/'+cancelled.reservationNo+'/cancel',{expectedStatus:'PENDING_PAYMENT'},200,'PUT')
assert.equal((await a('payments/mock',{...cancelled,paymentNo:oldPayment,success:true})).status,'CLOSED')
assert.equal((await find(a,cancelled.reservationNo)).refundNo,undefined)
const paid=await a('reservations',book(1,14,15),201)
const order=await find(a,paid.reservationNo)
assert.equal(order.student,'a'+stamp)
for (const actor of [admin,manager]) {
  assert.equal((await actor('admin/reservations')).find(o=>o.reservationNo===paid.reservationNo).student,'测试学生')
}
assert.equal(order.status,'PENDING_PAYMENT')
const attempt={...paid,paymentNo:order.paymentNo,success:false}
await b('payments/mock',attempt,404)
await a('payments/mock',{...paid,paymentNo:order.paymentNo},400)
assert.equal((await find(a,paid.reservationNo)).paymentNo,order.paymentNo)
assert.equal((await a('payments/mock',attempt)).status,'FAILED')
assert.equal((await a('payments/mock',attempt)).status,'FAILED')
const retry=await find(a,paid.reservationNo)
assert.equal(retry.expireTime,order.expireTime)
assert.notEqual(retry.paymentNo,order.paymentNo)
const pay=()=>a('payments/mock',{...paid,paymentNo:retry.paymentNo,success:true})
assert.deepEqual((await Promise.all([pay(),pay()])).map(r=>r.status),['SUCCESS','SUCCESS'])
assert.equal((await find(a,paid.reservationNo)).status,'CONFIRMED')
await a('reservations/'+paid.reservationNo+'/cancel',{expectedStatus:'PENDING_PAYMENT'},409,'PUT')
await a('reservations/'+paid.reservationNo+'/cancel',{},409,'PUT')
assert.equal((await find(a,paid.reservationNo)).status,'CONFIRMED')
assert.equal((await b('reservations/mine?no='+paid.reservationNo)).items.length,0)
assert.ok((await manager('admin/reservations')).every(o=>o.amount===undefined&&o.image==='badminton'))
await Promise.all([cancel(a,paid.reservationNo),cancel(a,paid.reservationNo)])
assert.equal((await find(a,paid.reservationNo)).paymentStatus,'REFUNDED')
await a('auth/logout',{},204)
await a('reservations/my',undefined,401)
console.log('PASS 权限范围、场地开关、并发预约、跨场与连续时限、计价、支付重试、幂等与退款')

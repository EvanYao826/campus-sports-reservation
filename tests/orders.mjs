// 独立 sports-orders 实例。仅修改本次创建的模拟支付样例，结束时恢复角色权限。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {client,login} from './client.mjs'
import {isolated} from './isolated.mjs'
const testProject=isolated(8183,'sports-orders')

const username='o'+Date.now()
const [admin,manager,student]=await Promise.all([login('admin'),login('manager'),login(username,true)])
const base='admin/orders'
const put=(actor,path,body,code=200)=>actor(path,body,code,'PUT')
const get=(actor,no,code=200)=>actor(base+'/'+no,undefined,code)
const list=(actor,params={},code=200)=>actor(base+'?'+new URLSearchParams({keyword:username,...params}),undefined,code)
const detail=no=>get(admin,no)
const mine=async no=>(await student('reservations/my')).find(o=>o.reservationNo===no)
const day=new Date(Date.parse((await student('venues')).now.slice(0,10))+4*86400000).toISOString().slice(0,10)
const courts=(await student('venues')).items
const book=async (venueId,hour)=>(await student('reservations',{
  ...locationOf(courts.find(v=>v.id===venueId)),venueId,start:day+'T'+hour+':00:00',minutes:60,expectedAmount:venueId===1?15:0
},201)).reservationNo
const pay=async(no,success=true)=>student('payments/mock',{reservationNo:no,paymentNo:(await mine(no)).paymentNo,success})
const reason='校队训练调整'
const full={expectedStatus:'CONFIRMED',refund:'FULL',reason}
const none={...full,refund:'NONE'}
const pending={...none,expectedStatus:'PENDING_PAYMENT'}
const cancel=(no,input,code=200)=>put(admin,base+'/'+no+'/cancel',input,code)
const costs=async()=>(await admin('admin/overview?days=1')).report.finance
const role='VENUE_MANAGER'
const original=(await admin('admin/roles')).roles.find(r=>r.code===role).permissions
const set=permissions=>put(admin,'admin/roles/'+role+'/permissions',{permissions},204)
await client()(base,undefined,401)
await list(student,{},401)
for(const bad of [{from:'2026-02-31'},{from:'2026-01-02',to:'2026-01-01'},{size:101},{page:0},{view:'other'},{status:'UNKNOWN'}]){
  await list(admin,bad,400)
}
const free=await book(2,10)
await get(manager,free,404)
await get(student,free,401)
await list(manager,{venueId:2},403)
await cancel(free,full,400)
await cancel(free,{...none,reason:'   '},400)
await cancel(free,none)
const notices=async no=>(await student('notices/my')).filter(n=>n.reservationNo===no)
assert.equal((await notices(free))[0].kind,'ADMIN_CANCELLED')
const unpaid=await book(1,11)
await cancel(unpaid,pending)
assert.equal((await mine(unpaid)).paymentStatus,'CLOSED')
assert.equal((await pay(unpaid)).status,'CLOSED')
const before=await costs()
const paid=await book(1,12)
await pay(paid,false)
await pay(paid)
await cancel(paid,pending,409)
await cancel(paid,{...full,refund:null},400)
await put(manager,base+'/'+paid+'/cancel',full,403)
await put(student,base+'/'+paid+'/cancel',full,403)
const receipt=(await mine(paid)).paymentNo
assert.match(receipt,/^[a-f0-9]{32}$/)
// 制造支付原额与预约快照不一致，验证退款登记失败后仍保留预约和收款。
const changeAmount=amount=>execFileSync('docker',['compose','-p',testProject,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports sports'],{
  input:"UPDATE payment_order SET amount="+amount+" WHERE payment_no='"+receipt+"';"
})
try {
  changeAmount(14)
  await cancel(paid,full,409)
  const retained=await mine(paid)
  assert.equal(retained.status,'CONFIRMED')
  assert.equal(retained.paymentStatus,'SUCCESS')
  assert.equal(retained.refundNo,undefined)
} finally { changeAmount(15) }
const attempt={...full,simulateFailure:true}
await Promise.all([cancel(paid,attempt),cancel(paid,attempt)])
const failed=await mine(paid)
const [oldNotice]=await notices(paid)
assert.equal(oldNotice.kind,'ADMIN_CANCELLED')
const replay=no=>put(student,'reservations/'+no+'/cancel',{expectedStatus:'CONFIRMED'})
assert.deepEqual(await replay(paid),{status:'CANCELLED',alreadyCancelled:true,refundStatus:'FAILED'})
assert.equal(failed.status,'CANCELLED')
assert.equal(failed.paymentStatus,'REFUNDING')
assert.equal(failed.refundStatus,'FAILED')
assert.equal(failed.cancelReason,reason)
assert.equal(failed.refundAmount,15)
assert.equal((await costs()).net,before.net+15)
assert.equal((await list(admin,{view:'refunds',status:'FAILED'})).total,1)
const retry=(actor,code=200)=>put(actor,'admin/refunds/'+failed.refundNo+'/retry',{},code)
await retry(manager,403)
// E11 非订单所有者在学生端不能用退款号操作后台退款。
const other=await login('student')
assert.equal((await other('reservations/mine?no='+paid)).items.length,0)
const eventsBefore=(await detail(paid)).events
await retry(other,403)
assert.deepEqual((await detail(paid)).events,eventsBefore)
assert.equal((await mine(paid)).refundStatus,'FAILED')
assert.equal((await mine(paid)).refundNo,failed.refundNo)
console.log('PASS E11 其他学生无法重试退款，退款号、状态和事件均未变化')
const replacement=await book(1,12)
await cancel(replacement,pending)
const hidden=await get(manager,paid)
assert.deepEqual(hidden.events.map(e=>e.action),['ADMIN_CANCELLED','CREATED'])
assert.equal(hidden.payments,undefined)
for (const key of ['amount','paymentNo','refundNo','refundStatus','paymentStatus','refundAmount','cancelReason','expireTime']) {
  assert.ok(!(key in hidden.order))
}
await list(manager,{view:'payments'},403)
await list(manager,{view:'refunds'},403)
assert.equal((await list(manager,{keyword:receipt})).total,0)
try {
  await set(['ORDER_VIEW','VENUE_VIEW','FINANCE_VIEW'])
  assert.equal((await get(manager,paid)).canRetry,false)
  assert.equal((await list(manager,{view:'refunds'})).total,1)
  assert.equal((await list(manager,{view:'payments',status:'FAILED'})).total,1)
  await get(manager,free,404)
  await retry(manager,403)
  await set([])
  await get(manager,paid,403)
  await list(manager,{},403)
} finally { await set(original) }
const overview=()=>admin('admin/overview?days=1')
const overdue=()=>list(admin,{view:'refunds',status:'OVERDUE'})
assert.equal((await manager('admin/overview?days=1')).overdueRefunds,null)
assert.ok((await overview()).failedRefunds>=1)
const baseline=(await overview()).overdueRefunds
assert.match(failed.refundNo,/^[0-9a-f]{32}$/)
const pendingSince=age=>execFileSync('docker',['compose','-p',testProject,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports sports'],{input:
    "UPDATE refund_order SET status='PENDING',created_at=NOW()-INTERVAL "+age+" MINUTE WHERE refund_no='"+failed.refundNo+"';"})
pendingSince(1)
assert.equal((await overdue()).total,0)
assert.equal((await overview()).overdueRefunds,baseline)
pendingSince(1440)
assert.equal((await overdue()).total,1)
assert.equal((await overview()).overdueRefunds,baseline+1)
await Promise.all([retry(admin),retry(admin)])
assert.equal((await overdue()).total,0)
assert.equal((await overview()).overdueRefunds,baseline)
const done=await mine(paid)
assert.equal(done.refundNo,failed.refundNo)
assert.equal(done.paymentStatus,'REFUNDED')
assert.deepEqual(await replay(paid),{status:'CANCELLED',alreadyCancelled:true,refundStatus:'SUCCESS'})
const [updatedNotice]=await notices(paid)
assert.equal(updatedNotice.id,oldNotice.id)
assert.equal(updatedNotice.revision,oldNotice.revision+1)
const read='notices/'+oldNotice.id+'/read'
const unread=await student('notices/unread')
await put(student,read,{},400)
await put(student,read,{revision:oldNotice.revision},409)
assert.equal(await student('notices/unread'),unread)
assert.ok(!(await notices(paid))[0].readAt)
await put(student,read,{revision:updatedNotice.revision},204)
await put(student,read,{revision:updatedNotice.revision},204)
assert.equal(await student('notices/unread'),unread-1)
assert.deepEqual((await notices(paid)).map(n=>n.kind),['REFUNDED'])
assert.ok(done.refundedAt)
const d=await detail(paid)
assert.equal(d.payments.length,2)
assert.deepEqual(d.events.filter(e=>e.action==='REFUND_RETRIED').map(e=>e.actor),['admin'])
assert.equal((await costs()).net,before.net)
const keep=await book(1,14)
await pay(keep)
await cancel(keep,none)
assert.deepEqual(await replay(keep),{status:'CANCELLED',alreadyCancelled:true,refundStatus:'NONE'})
const retained=await mine(keep)
assert.equal(retained.paymentStatus,'SUCCESS')
assert.equal(retained.refundNo,undefined)
assert.equal(retained.status,'CANCELLED')
assert.equal((await costs()).net,before.net+15)
const scope={from:day,to:day,venueId:1,status:'CANCELLED',size:2}
const first=await list(admin,scope), second=await list(admin,{...scope,page:2})
assert.equal(first.total,4)
assert.equal(new Set([...first.items,...second.items].map(o=>o.reservationNo)).size,4)
assert.equal((await list(admin,{view:'payments',keyword:receipt})).total,1)
assert.equal((await list(admin,{view:'refunds',keyword:done.refundNo})).total,1)
assert.equal((await list(admin,{view:'refunds',status:'SUCCESS'})).total,1)
console.log('PASS 订单分页、越权与撤权、人工取消、退款登记回滚、失败释放、并发原号重试、不退款及收退款对账')

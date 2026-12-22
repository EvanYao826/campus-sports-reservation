// 仅在 sports-check 空白演示环境运行。临时调整价格、权限和通知表约束，勿与其他脚本并行。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { client, login } from './client.mjs'

import {isolated} from './isolated.mjs'
const testProject=isolated(8181,'sports-check')
const db = input => execFileSync('docker',['compose','-p',testProject,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports -N sports'],{input,encoding:'utf8'}).trim()
const stamp = Date.now()
const [a,b,admin,manager] = await Promise.all([login('ma'+stamp,true), login('mb'+stamp,true), login('admin'), login('manager')])
const base = 'admin/maintenance'
const put = (user,path,body={},code=204) => user(path,body,code,'PUT')
const preview = (user,data,code=200) => user(base+'/preview',data,code)
const save = (user,data,code=201) => user(base,data,code)
const revoke = (user,id,code) => put(user,base+'/'+id+'/revoke',{},code)
const grant = (permissions,code) => put(admin,'admin/roles/VENUE_MANAGER/permissions',{permissions},code)
const original = (await admin('admin/roles')).roles.find(r=>r.code==='VENUE_MANAGER').permissions
const day = new Date(Date.parse((await a('venues')).now.slice(0,10))+3*86400000).toISOString().slice(0,10)
const time = h => day+'T'+h+':00:00'
const plan = {venueId:1,startTime:time(10),endTime:time(13),reason:'维护回归'+stamp}
const venue=locationOf((await a('venues')).items[0])
const book = async (user,h,expectedAmount=15,code=201) => (await user('reservations',
  {...venue,venueId:1,start:time(h),minutes:60,expectedAmount},code)).reservationNo
const mine = async (user,no) => (await user('reservations/my')).find(o=>o.reservationNo===no)
const pay = (user,o) => user('payments/mock',{reservationNo:o.reservationNo,paymentNo:o.paymentNo,success:true})
const notice = user => user('notices/my')
const confirm = async (user,draft) => save(user,{...draft,...await preview(user,draft)})
const list = (user=admin) => user(base)
const originalPrices = (await admin('admin/venues/1/settings')).prices
const price = async data => put(admin,'admin/venues/1/prices',{...data,revision:(await admin('admin/venues/1/settings')).prices.revision})
const orderId = no => {
  assert.match(no,/^[a-f0-9]{32}$/)
  const id = db("SELECT id FROM reservation WHERE reservation_no='"+no+"';")
  assert.match(id,/^\d+$/)
  return id
}

await client()('notices/my',undefined,401)
await a(base,undefined,401)
await manager(base,undefined,403)
await preview(manager,plan,403)
await preview(admin,{...plan,reason:' '},400)
await preview(admin,{...plan,endTime:time(10)},400)
await grant(['VENUE_MAINTAIN'],400)
try {
  await grant(['VENUE_VIEW','VENUE_MAINTAIN'])
  await preview(manager,{...plan,venueId:2},403)
  await save(manager,{...plan,venueId:2},403)
  const other = await confirm(admin,{...plan,venueId:2})
  assert.ok(!(await list(manager)).some(p=>p.id===other.id))
  await revoke(manager,other.id,403)
  await revoke(admin,other.id)

  // 临时切换收费方式，保留一笔免费快照，随后恢复原价。
  let free
  try {
    await price({pricingType:'FREE',rates:[]})
    free = await book(a,10,0)
  } finally { await price(originalPrices) }
  const unpaid = await book(b,11)
  const pending = await mine(b,unpaid)
  const paid = await book(a,12)
  const adjacent = await book(b,13)
  const impact = await preview(manager,plan)
  assert.equal(impact.affected,3)
  assert.deepEqual(Object.keys(impact).sort(),['affected','free','paid','previewKey','unpaid'])
  const submission = {...plan,previewKey:impact.previewKey}
  // 预览后，原待付单支付成功。维护必须改为登记退款。
  await pay(a,await mine(a,paid))
  const totals=await preview(admin,plan)
  assert.deepEqual([totals.free,totals.unpaid,totals.paid,totals.refundTotal],[1,1,1,15])
  const id = orderId(paid)
  db('ALTER TABLE user_notice ADD CONSTRAINT test_notice_failure CHECK (reservation_id <> '+id+');')
  try {
    await save(manager,submission,500)
    assert.equal((await mine(a,free)).status,'CONFIRMED')
    assert.equal((await mine(b,unpaid)).paymentStatus,'PENDING')
    assert.equal((await mine(a,paid)).paymentStatus,'SUCCESS')
    assert.equal((await mine(a,paid)).refundNo,undefined)
    assert.equal((await notice(a)).length+(await notice(b)).length,0)
    assert.ok(!(await list()).some(p=>p.reason===plan.reason && p.venueId===1))
  } finally { db('ALTER TABLE user_notice DROP CHECK test_notice_failure;') }

  const created = await save(manager,submission)
  assert.equal(created.affected,3)
  await save(manager,submission,409)
  assert.equal((await mine(a,free)).status,'CANCELLED')
  assert.equal((await mine(a,free)).paymentNo,undefined)
  assert.equal((await mine(b,unpaid)).paymentStatus,'CLOSED')
  assert.equal((await pay(b,pending)).status,'CLOSED')
  assert.equal((await mine(b,adjacent)).status,'PENDING_PAYMENT')
  const refund = await mine(a,paid)
  assert.equal(refund.refundAmount,15)
  assert.equal(refund.paymentStatus,'REFUNDED')
  assert.equal(refund.cancelReason,plan.reason)
  const detail = await admin('admin/orders/'+paid)
  assert.equal(detail.events.filter(e=>e.action==='MAINTENANCE_CANCELLED' && e.actor==='manager').length,1)
  assert.equal(detail.events.filter(e=>e.action==='REFUNDED').length,1)
  assert.equal((await list(manager)).find(p=>p.id===created.id).affected,3)
  const messages = await notice(a)
  assert.deepEqual(messages.map(n=>n.reservationNo).sort(),[paid,free].sort())
  assert.deepEqual((await notice(b)).map(n=>n.reservationNo),[unpaid])
  assert.equal(await a('notices/unread'),2)
  const refunded=messages.find(n=>n.kind==='MAINTENANCE_REFUNDED')
  const read = 'notices/'+refunded.id+'/read'
  assert.equal(refunded.revision,1)
  await put(b,read,{revision:1},404)
  await put(a,read,{revision:0},409)
  assert.equal(await a('notices/unread'),2)
  await put(a,read,{revision:1})
  await put(a,read,{revision:1})
  assert.equal(await a('notices/unread'),1)
  await book(a,10,15,409)
  const slots = (await a('venues/1/availability?date='+day+'&minutes=60')).slots
  assert.equal(slots.find(s=>s.start===time(10)).reason,'维护中')
  const edited = await confirm(manager,{...plan,startTime:time(11),replaceId:created.id,reason:'调整时间'})
  assert.equal(edited.affected,0)
  assert.equal((await notice(a))[0].reason,plan.reason)
  await grant(original)
  await revoke(manager,edited.id,403)
  await revoke(admin,edited.id)
  assert.equal((await mine(a,paid)).status,'CANCELLED')
  await put(b,'reservations/'+adjacent+'/cancel',{expectedStatus:'PENDING_PAYMENT'},200)

  const again = await book(a,10)
  const check = orderId(again)
  const beforeCheckin = await preview(admin,plan)
  db("INSERT INTO reservation_checkin(reservation_id,checkin_time,operator_id) SELECT "+check+",NOW(),id FROM sys_user WHERE username='admin';")
  try {
    await pay(a,await mine(a,again))
    await save(admin,{...plan,...beforeCheckin},409)
    await preview(admin,plan,409)
    assert.equal((await mine(a,again)).status,'CONFIRMED')
  } finally { db("DELETE FROM reservation_checkin WHERE reservation_id="+check+";") }
  const instantPlan = {venueId:1,immediate:true,endTime:time(10),reason:'临时关闭'}
  // 模拟已开场但尚未签到，结束时间仍在未来。
  db("UPDATE reservation SET start_time=NOW()-INTERVAL 10 MINUTE, end_time=NOW()+INTERVAL 50 MINUTE WHERE id="+check+";")
  try {
    await preview(admin,instantPlan,409)
    assert.equal((await mine(a,again)).status,'CONFIRMED')
  } finally {
    db("UPDATE reservation SET start_time='"+time(10)+"',end_time='"+time(11)+"' WHERE id="+check+";")
  }
  await put(a,'reservations/'+again+'/cancel',{expectedStatus:'CONFIRMED'},200)

  // 预约和维护并发。新订单先提交时必须重新确认范围，维护先提交时禁止下单。
  const initial = await preview(admin,plan)
  const race = await Promise.allSettled([save(admin,{...plan,...initial}),book(a,10)])
  assert.equal(race.filter(r=>r.status==='fulfilled').length,1)
  assert.match(race.find(r=>r.status==='rejected').reason.message,/ 409 /)
  const current = race[0].status==='fulfilled' ? race[0].value : await confirm(admin,plan)
  if (race[1].status==='fulfilled') assert.equal((await mine(a,race[1].value)).status,'CANCELLED')
  await revoke(admin,current.id)

  const outcomes = {SUCCESS:0,CLOSED:0}
  for (let round=0; round<12; round++) {
    const concurrent = await book(a,10)
    const attempt = await mine(a,concurrent)
    const ready = await preview(admin,plan)
    const maintain = () => save(admin,{...plan,...ready})
    const charge = () => pay(a,attempt)
    const [result,receipt] = round%2 ? (await Promise.all([charge(),maintain()])).reverse()
      : await Promise.all([maintain(),charge()])
    assert.ok(['SUCCESS','CLOSED'].includes(receipt.status))
    outcomes[receipt.status]++
    const after = await mine(a,concurrent)
    assert.equal(after.status,'CANCELLED')
    assert.equal(after.paymentStatus,receipt.status==='SUCCESS'?'REFUNDED':'CLOSED')
    assert.equal((await notice(a)).filter(n=>n.reservationNo===concurrent).length,1)
    await revoke(admin,result.id)
  }
  console.log('并发支付终态',outcomes)
  const instant = await confirm(admin,instantPlan)
  assert.equal((await list()).find(p=>p.id===instant.id).status,'ACTIVE')
  await revoke(admin,instant.id)
  console.log('PASS 维护范围、三类清退、相邻保留、通知回滚、退款、个人已读、修改撤销、签到保护、并发预约与支付')
} finally { await grant(original) }

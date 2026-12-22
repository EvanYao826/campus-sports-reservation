// 仅在独立回归库串行执行。两种等待分别发生在支付单加锁时、确认后写事件时。
import assert from 'node:assert/strict'
import {execFileSync, spawn} from 'node:child_process'
import {once} from 'node:events'
import {setTimeout as delay} from 'node:timers/promises'
import {login,locationOf} from './client.mjs'
import {isolated} from './isolated.mjs'

const project=isolated(8191,'sports-review')
const args=['compose','-p',project,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports -N --unbuffered sports']
const sql=input=>execFileSync('docker',args,{input,encoding:'utf8',stdio:'pipe'}).trim()
const stamp=Date.now()
const a=await login('limitA'+stamp,true), b=await login('limitB'+stamp,true)
const day=new Date(Date.parse((await a('venues')).now.slice(0,10))+5*86400000).toISOString().slice(0,10)
const schedule=id=>a('venues/'+id+'/availability?date='+day+'&minutes=60')
const paid=await schedule(1), free=await schedule(2)
const receipt=async (student,no)=>(await student('reservations/mine?no='+no)).items[0]
const pay=(student,{reservationNo,paymentNo})=>student('payments/mock',{reservationNo,paymentNo,success:true})
const cancel=(student,no)=>student('reservations/'+no+'/cancel',{expectedStatus:'CONFIRMED'},200,'PUT')

for(const beforePayment of [true,false]) {
  const slot=paid.slots.find(s=>!s.reason && s.amount>0 && free.slots.some(f=>!f.reason && f.start===s.start))
  assert.ok(slot,'需要两个场地同一小时空闲')
  const book=(student,court,code)=>student('reservations',{...locationOf(court.venue),venueId:court.venue.id,
    start:slot.start,minutes:60,expectedAmount:court===paid?slot.amount:0},code)
  const {reservationNo}=await book(a,paid,201)
  const first=await receipt(a,reservationNo)
  assert.match(first.paymentNo,/^[0-9a-f]{32}$/)
  assert.match(reservationNo,/^[0-9a-f]{32}$/)
  const gate=spawn('docker',args,{stdio:['pipe','pipe','inherit']})
  const closed=once(gate,'close')
  let result, sameCourt, sameStudent
  try {
    const lock=beforePayment
      ? "START TRANSACTION; SELECT payment_no FROM payment_order WHERE payment_no='"+first.paymentNo+"' FOR UPDATE;"
      : "SET TRANSACTION ISOLATION LEVEL REPEATABLE READ; START TRANSACTION; "+
        "SELECT id FROM reservation_event WHERE reservation_id=(SELECT id FROM reservation WHERE reservation_no='"+reservationNo+"') FOR UPDATE;"
    gate.stdin.write("UPDATE reservation SET expire_time=NOW()+INTERVAL 5 SECOND WHERE reservation_no='"+reservationNo+"'; "+lock+"\n")
    await Promise.race([once(gate.stdout,'data',{signal:AbortSignal.timeout(8000)}),
      closed.then(()=>{throw Error('未取得测试锁')})])
    result=pay(a,first)
    // 确认付款事务实际持有预约锁，不能把接口还未开始误判为跨截止点竞争。
    let locked=false
    for(let i=0;i<8 && !locked;i++) {
      await delay(120)
      try { sql("SET SESSION lock_wait_timeout=2; START TRANSACTION; SELECT id FROM reservation WHERE reservation_no='"+reservationNo+"' FOR UPDATE NOWAIT; ROLLBACK;") }
      catch(e) {
        if(!e.stderr.includes('3572')) throw e
        locked=true
      }
    }
    assert.ok(locked)
    await delay(5500)
    sameCourt=book(b,paid,beforePayment?201:409)
    sameStudent=book(a,free,beforePayment?201:409)
    // 让两个重订请求在付款事务未提交时到达。放锁前两者都不能越过占用检查。
    const pending=await Promise.race([sameCourt,sameStudent,result,delay(500,'waiting')])
    assert.equal(pending,'waiting')
  } finally {
    gate.stdin.end('COMMIT;\n')
    await closed
  }
  const [payment,replacement,otherCourt]=await Promise.all([result,sameCourt,sameStudent])
  const original=await receipt(a,reservationNo)
  assert.equal(payment.status,beforePayment?'EXPIRED':'SUCCESS')
  assert.equal(original.status,beforePayment?'EXPIRED':'CONFIRMED')
  assert.equal(original.paymentStatus,beforePayment?'CLOSED':'SUCCESS')
  if(beforePayment) {
    assert.equal((await pay(b,await receipt(b,replacement.reservationNo))).status,'SUCCESS')
    assert.equal((await pay(a,first)).status,'EXPIRED')
    await cancel(a,otherCourt.reservationNo)
  }
  const rows=sql("SELECT COUNT(*),COUNT(p.paid_at) FROM reservation r LEFT JOIN payment_order p ON p.reservation_id=r.id "+
    "WHERE r.venue_id=1 AND r.start_time='"+slot.start+"' AND r.status='CONFIRMED';")
  assert.equal(rows,'1\t1')
  if(beforePayment) await cancel(b,replacement.reservationNo)
  else await cancel(a,reservationNo)
  console.log('PASS',beforePayment?'等待支付锁跨截止点，原单关闭且重订可付':'确认后提交延迟，同场和本人跨场重订均被拒绝')
}

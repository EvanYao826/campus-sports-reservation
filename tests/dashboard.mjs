// 独立实例上建立跨日订单，核对增量并仅清理本次生成的测试记录。
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { client, login } from './client.mjs'
import {isolated} from './isolated.mjs'
const testProject=isolated(8181,'sports-check')
const admin=await login('admin'), manager=await login('manager')
const report=async(user,days)=>(await user('admin/overview?days='+days)).report
await client()('admin/overview?days=7',undefined,401)
await (await login('student'))('admin/overview?days=7',undefined,401)
await admin('admin/overview?days=8',undefined,400)
assert.equal((await admin('admin/overview')).report,null)
const db=input=>execFileSync('docker',['compose','-p',testProject,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u sports sports'],{input,encoding:'utf8'})
const id=()=>randomUUID().replaceAll('-','')
const first=id(), second=id(), cancelled=id(), payment=id(), refund=id()
const today=await report(admin,1), week=await report(admin,7), scoped=await report(manager,7)
const total=r=>r.bookings.filter(b=>b.day>=r.fromDate).reduce((n,b)=>n+b.total,0)
const count=(r,v)=>r.courts.find(c=>c.id===v).total
const date=today.toDate
const popular=async()=> (await client()('venues/popular')).map(v=>[v.id,v.total])
const custom=(actor,from,to,venueId,code=200)=>actor('admin/overview?'+new URLSearchParams({from,to,venueId}),undefined,code)
await custom(manager,date,date,2,403)
await custom(admin,date,date,999999,404)
await custom(admin,'2020-01-01','2021-01-01',1,400)
await admin('admin/overview?from='+date,undefined,400)
const empty=(await custom(admin,'2001-01-01','2001-01-01',1)).report
assert.deepEqual(empty.finance,{receipts:0,refunds:0,net:0})
assert.deepEqual(empty.states,[])
const single=async(from,to)=>(await custom(admin,from,to,3)).report
const previous=new Date(Date.parse(date)-86400000).toISOString().slice(0,10)
const paidBefore=await single(previous,previous), refundedBefore=await single(date,date)
const netBefore=(await single(previous,date)).finance.net
assert.match(date,/^\d{4}-\d\d-\d\d$/)
try {
  db(`
    START TRANSACTION;
    SET @student=(SELECT id FROM sys_user WHERE username='student');
    SET @start=DATE_SUB('${date} 15:00:00',INTERVAL 1 DAY);
    INSERT INTO reservation(reservation_no,user_id,venue_id,venue_name_snapshot,start_time,end_time,amount,price_snapshot,status)
    VALUES ('${first}',@student,1,'工作台甲',@start,@start+INTERVAL 1 HOUR,15,'[15,15]','CONFIRMED'),
           ('${second}',@student,2,'工作台乙',@start,@start+INTERVAL 1 HOUR,0,'[0,0]','CONFIRMED'),
           ('${cancelled}',@student,3,'已退单',@start,@start+INTERVAL 1 HOUR,20,'[20,20]','CANCELLED');
    SET @r=(SELECT id FROM reservation WHERE reservation_no='${cancelled}');
    INSERT INTO payment_order(payment_no,reservation_id,amount,status,paid_at)
    VALUES ('${id()}',@r,20,'FAILED',NULL),('${id()}',@r,20,'FAILED',NULL),('${payment}',@r,20,'REFUNDED',@start);
    INSERT INTO refund_order(refund_no,payment_id,amount,reason,status,refunded_at)
    SELECT '${refund}',id,20,'测试','SUCCESS','${date} 00:00:00' FROM payment_order WHERE payment_no='${payment}';
    UPDATE payment_order SET created_at=DATE_SUB(@start,INTERVAL 1 DAY) WHERE payment_no='${payment}';
    UPDATE refund_order SET created_at=@start WHERE refund_no='${refund}';
    COMMIT;`)
  const details=(view,status,keyword,from=date,to=date)=>admin('admin/orders?'+new URLSearchParams({view,status,keyword,from,to}))
  const yesterday=new Date(Date.parse(date)-86400000).toISOString().slice(0,10)
  const scopedOne=(await custom(manager,yesterday,yesterday,1)).report
  assert.ok(!('finance' in scopedOne))
  assert.deepEqual(scopedOne.courts.map(v=>v.id),[1])
  assert.equal(scopedOne.latest[0].reservationNo,first)
  for(const {status,total} of scopedOne.states) {
    const q=new URLSearchParams({status,venueId:1,from:yesterday,to:yesterday})
    assert.equal((await manager('admin/orders?'+q)).total,total)
  }
  const received=await single(yesterday,yesterday), returned=await single(date,date)
  assert.equal(received.finance.receipts,paidBefore.finance.receipts+20)
  assert.equal(returned.finance.refunds,refundedBefore.finance.refunds+20)
  assert.equal((await single(yesterday,date)).finance.net,netBefore)
  const expected=db(`SELECT venue_id,COUNT(*) FROM reservation JOIN venue ON venue.id=venue_id
    WHERE venue.status='OPEN' AND reservation.status IN ('CONFIRMED','COMPLETED')
      AND reservation.created_at BETWEEN NOW()-INTERVAL 7 DAY AND NOW()
    GROUP BY venue_id ORDER BY COUNT(*) DESC, venue_id LIMIT 3`)
    .trim().split('\n').slice(1).map(row=>row.split('\t').map(Number))
  assert.ok(expected.length)
  const rank=await popular()
  assert.deepEqual(rank,[...rank].sort((a,b)=>b[1]-a[1]||a[0]-b[0]))
  assert.deepEqual(rank,expected)
  assert.equal((await details('refunds','RETURNED',refund)).total,1)
  assert.equal((await details('refunds','SUCCESS',refund)).total,0)
  assert.equal((await details('payments','RECEIVED',payment,yesterday,yesterday)).total,1)
  assert.equal((await details('payments','RECEIVED',payment)).total,0)
  assert.equal((await details('orders','VALID','工作台',yesterday,yesterday)).total,2)
  const now=await report(admin,1), current=await report(admin,7), m=await report(manager,7)
  assert.equal(total(now),total(today))
  assert.equal(total(current),total(week)+2)
  assert.equal(count(current,1),count(week,1)+1)
  assert.equal(count(current,2),count(week,2)+1)
  assert.equal(total(m),total(scoped)+1)
  assert.deepEqual(m.courts.map(c=>c.id),[1])
  assert.equal(m.latest[0].reservationNo,first)
  assert.ok(!('finance' in m) && !('newStudents' in m) && m.latest.every(o=>!('amount' in o)))
  assert.equal(now.finance.net,today.finance.net-20)
  assert.equal(current.finance.receipts,week.finance.receipts+20)
  assert.equal(current.finance.refunds,week.finance.refunds+20)
  assert.equal(current.finance.net,week.finance.net)
  assert.equal(current.latest[0].amount,20)
  assert.equal((await report(admin,30)).toDate,date)
  console.log('PASS 按开场时间汇总、跨日退款、失败重试、场地隔离和财务隐藏')
} finally {
  db(`START TRANSACTION;
    DELETE FROM refund_order WHERE refund_no='${refund}';
    DELETE FROM payment_order WHERE reservation_id=(SELECT id FROM reservation WHERE reservation_no='${cancelled}');
    DELETE FROM reservation WHERE reservation_no IN ('${first}','${second}','${cancelled}');
    COMMIT;`)
}

// 只操作交付演练专用项目。源库和恢复库在演练期间都应暂停其他写入。
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { isDeepStrictEqual } from 'node:util'
import { login } from './client.mjs'

const source='sports-review', proof='sports-proof', target='sports-restore'
const compose=(project,...args)=>['compose','-p',project,...args]
const run=(project,command,input)=>execFileSync('docker',[
  ...compose(project,'exec','-T','db','sh','-ec'),
  'export MYSQL_PWD="$MYSQL_PASSWORD"; '+command
],{input,maxBuffer:128*1024*1024})
const query=(project,sql)=>run(project,'mysql -N -B -u sports sports',sql).toString().trim()
const dump=(project,options)=>run(project,'mysqldump -u sports --no-tablespaces --single-transaction '+
  '--skip-comments --skip-add-drop-table --set-gtid-purged=OFF --hex-blob --order-by-primary '+options+' sports')
const checkPort=(project,port)=>assert.equal(
  execFileSync('docker',compose(project,'port','app','8080'),{encoding:'utf8'}).trim(),'127.0.0.1:'+port)

function schema(project) {
  const ddl=dump(project,'--no-data').toString().replace(/ AUTO_INCREMENT=\d+\b/g,'')
  const count=ddl.match(/^CREATE TABLE /gm)?.length
  assert.ok(count>0)
  assert.equal(query(project,'SELECT version FROM flyway_schema_history WHERE success=1 ORDER BY installed_rank DESC LIMIT 1'),'18')
  return {ddl,count}
}

function compareSchema(project) {
  const expected=schema(source)
  assert.deepEqual(schema(project),expected)
  console.log('PASS V18，建表定义一致，表数',expected.count)
}

function restore() {
  checkPort(source,8191)
  assert.equal(query(target,'SHOW TABLES'),'','目标库已有表，停止恢复')
  mkdirSync('.local/backups',{recursive:true})
  const folder=mkdtempSync('.local/backups/delivery-')
  const file=folder+'/sports.sql'
  writeFileSync(file,dump(source,''),{flag:'wx',mode:0o600})
  console.log('隔离库备份',file)
  run(target,'mysql -u sports sports',readFileSync(file))
  compareSchema(target)
  const data=project=>dump(project,'--no-create-info --skip-extended-insert')
  assert.ok(data(source).equals(data(target)),'全库数据不一致，检查是否有并发写入')
  console.log('PASS 全部表数据按主键导出后逐字节一致')
}

async function studentReceipt(port) {
  const student=await login('student',false,'student','http://127.0.0.1:'+port)
  const notices=await student('notices/my')
  const order=(await student('reservations/my')).find(o=>o.refundStatus==='SUCCESS' &&
    o.paymentNo && o.refundNo && notices.some(n=>n.reservationNo===o.reservationNo))
  assert.ok(order,'先完成 booking-browser.mjs 中的订单退款与消息测试')
  const messages=notices.filter(n=>n.reservationNo===order.reservationNo)
  return {order,messages}
}

async function verify() {
  checkPort(source,8191)
  checkPort(target,8193)
  const amounts=`
    SELECT COUNT(*) FROM reservation;
    SELECT COUNT(*),SUM(amount) FROM payment_order WHERE paid_at IS NOT NULL;
    SELECT COUNT(*),SUM(amount) FROM refund_order WHERE refunded_at IS NOT NULL;
    SELECT COUNT(*) FROM user_notice;
  `
  const totals=query(source,amounts)
  assert.equal(query(target,amounts),totals)
  console.log('PASS 预约、收款、退款和消息核对一致\n'+totals)
  const before=await studentReceipt(8191)
  const after=await studentReceipt(8193)
  assert.ok(isDeepStrictEqual(before,after),'恢复后的订单、收退款或关联消息不一致')
  console.log('PASS 独立登录后同一笔预约、支付、退款和消息一致')
}

switch(process.argv[2]) {
  case 'schema': compareSchema(proof); break
  case 'restore': restore(); break
  case 'verify': await verify(); break
  default: throw Error('请选择 schema、restore 或 verify')
}

// 仅调整本次测试订单的截止时间，避免等待十分钟。数据库和应用都必须属于 sports-check。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {setTimeout as delay} from 'node:timers/promises'
import {login} from './client.mjs'

import {isolated} from './isolated.mjs'
const testProject=isolated(8181,'sports-check')
const student = await login('expiry' + Date.now(), true)
const today = (await student('venues')).now.slice(0, 10)
const day = new Date(Date.parse(today) + 6 * 86400000).toISOString().slice(0, 10)
const slot = {...locationOf((await student('venues')).items[2]),venueId: 3, start: day + 'T10:00:00', minutes: 90, expectedAmount: 30}
const book = () => student('reservations', slot, 201)
const {reservationNo} = await book()
assert.match(reservationNo, /^[a-f0-9]{32}$/)
const find = async () => (await student('reservations/my')).find(o => o.reservationNo === reservationNo)
const order = await find()
assert.equal(order.status, 'PENDING_PAYMENT')
const sql = `UPDATE reservation SET expire_time = NOW() - INTERVAL 1 SECOND
             WHERE reservation_no = '${reservationNo}' AND status = 'PENDING_PAYMENT';
             SELECT ROW_COUNT();`
const changed = execFileSync('docker', ['compose', '-p', testProject, 'exec', '-T', 'db',
  'sh', '-c', 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports -N sports'], {input: sql, encoding: 'utf8'})
assert.equal(changed.trim(), '1')
for (let i = 0; i < 12 && (await find()).status !== 'EXPIRED'; i++) await delay(1000)
const expired = await find()
assert.equal(expired.status, 'EXPIRED')
assert.equal(expired.paymentStatus, 'CLOSED')
const replacement = await book()
const late = await student('payments/mock', {reservationNo, paymentNo: order.paymentNo, success: true})
assert.equal(late.status, 'EXPIRED')
assert.equal((await find()).paymentStatus, 'CLOSED')
await student('reservations/' + replacement.reservationNo + '/cancel', {expectedStatus:'PENDING_PAYMENT'}, 200, 'PUT')
console.log('PASS 定时关闭支付单、释放预约时段、拒绝迟到的支付结果')

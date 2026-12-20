// 只在独立测试库中运行。测试会临时修改场馆管理员的角色权限并在结束时还原。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import {client, login} from './client.mjs'

import {isolated} from './isolated.mjs'
isolated(8181,'sports-check')
const stamp = String(Date.now())
const [admin, teacher, student] = await Promise.all([
  login('admin'), login('manager'), login('s'+stamp, true)
])
const guest = client()
const users = 'admin/users'
const overview = 'admin/overview'
const roles = 'admin/roles'
const savePermissions = (permissions, status = 204) =>
  admin(roles+'/VENUE_MANAGER/permissions', {permissions}, status, 'PUT')
const role = 'VENUE_MANAGER'
const {user:me} = await admin('auth/session')
const options = await admin(roles)
const original = options.roles.find(r=>r.code===role).permissions
const staff = {username:'m'+stamp, password:'AdminTest89', role, venueIds:[1,2]}
const authenticate = async (status=204) => {
  const user = client('admin')
  await user('auth/session')
  await user('auth/login', new URLSearchParams({username:staff.username,password:staff.password}), status)
  if (status===204) await user('auth/session')
  return user
}
const setStatus = (id,status,expected=204) => admin(users+'/'+id+'/status',{status},expected,'PUT')
const setAccess = (id,role,venueIds,expected=204) => admin(users+'/'+id+'/access',{role,venueIds},expected,'PUT')
await guest(overview,undefined,401)
await student(overview,undefined,401)
for (const actor of [student,teacher]) {
  const status = actor === student ? 401 : 403
  await actor(users+'?group=students',undefined,status)
  await actor(roles,undefined,status)
  await actor(users+'/staff',staff,403)
  await actor(roles+'/VENUE_MANAGER/permissions',{permissions:[]},403,'PUT')
}
const dashboard = await admin(overview)
assert.equal(dashboard.venueCount,4)
assert.ok(dashboard.students > 0 && dashboard.staff >= 2)
assert.equal((await teacher(overview)).students,null)
await admin(users+'?group=students&page=0',undefined,400)
const students = await admin(users+'?group=students&keyword='+stamp+'&size=1')
assert.equal(students.total,1)
const target = students.items[0]
assert.equal(typeof target.id,'string')
assert.equal(typeof me.id,'string')
assert.equal(target.studentNo,'s'+stamp)
for (const name of ['realName','password','contact']) assert.ok(!(name in target))
// 生成一笔可核对的本场地流水，让财务权限检查不依赖其他测试数据。
const day = new Date(Date.parse((await student('venues')).now.slice(0,10))+5*86400000).toISOString().slice(0,10)
const {reservationNo} = await student('reservations',{
  ...locationOf((await student('venues')).items[0]),venueId:1, start:day+'T15:00:00', minutes:60, expectedAmount:15
},201)
assert.equal((await admin(users+'/'+target.id+'/impact')).pending,1)
const payment=(await student('reservations/my'))[0]
await student('payments/mock',{reservationNo,paymentNo:payment.paymentNo,success:true})
const proposal={title:'停用测试',sport:'篮球',organizer:'学生会',location:'西区',capacity:1,
  startTime:day+'T15:00:00',endTime:day+'T17:00:00',description:'影响预览'}
const activity=(await student('activities',proposal,201)).id
await admin('admin/activities/'+activity+'/review',{decision:'APPROVED'},204,'PUT')
const signup='activities/'+activity+'/registration'
const conflict=await student(signup,{},409,'PUT')
assert.equal(conflict.conflicts[0].name,'综合馆羽毛球场')
await student(signup,{conflicts:conflict.conflicts},204,'PUT')
const impact=()=>admin(users+'/'+target.id+'/impact')
assert.deepEqual(await impact(),{confirmed:1,pending:0,inProgress:0,joined:1,hosted:1})
await setAccess(target.id,'ADMIN',[],400)
await setStatus(me.id,'DISABLED',409)
await setAccess(me.id,role,[1],409)
await setStatus(target.id,'DISABLED')
assert.equal((await admin(users+'?group=students&keyword='+stamp+'&status=DISABLED')).total,1)
await student('reservations/my',undefined,401)
assert.deepEqual(await impact(),{confirmed:1,pending:0,inProgress:0,joined:1,hosted:1})
await admin('admin/orders/'+reservationNo+'/cancel',{expectedStatus:'CONFIRMED',reason:'管理员核实',refund:'FULL'},200,'PUT')
assert.equal((await admin('admin/orders/'+reservationNo)).order.refundStatus,'SUCCESS')
const signups=users+'/'+target.id+'/signups'
assert.equal((await admin(signups))[0].id,activity)
const release=signups+'/'+activity+'/release'
await admin(release,{reason:'已核实',revision:0},204,'PUT')
assert.equal((await impact()).joined,0)
assert.equal((await guest('activities/'+activity)).count,0)
await admin(release,{reason:'已核实',revision:0},409,'PUT')
await setStatus(target.id,'ACTIVE')
await admin(release,{reason:'已核实',revision:0},409,'PUT')
await student('reservations/my',undefined,401)
await admin(users+'/staff',{...staff,role:'STUDENT'},400)
await admin(users+'/staff',{...staff,venueIds:[999999]},400)
const {id} = await admin(users+'/staff',staff,201)
assert.equal(typeof id,'string')
await admin(users+'/staff',staff,409)
const manager = await authenticate()
const assigned = () => admin(users+'/'+id+'/venues')
assert.deepEqual(await assigned(),[1,2])
assert.equal((await manager(overview)).venueCount,2)
const list = async () => (await manager('admin/venues')).map(v=>v.id)
assert.deepEqual(await list(),[1,2])
await setAccess(id,role,[1,999999],400)
assert.deepEqual(await assigned(),[1,2])
await setAccess(id,role,[1])
assert.deepEqual(await list(),[1])
await savePermissions(['USER_MANAGE'],400)
await savePermissions(['FINANCE_VIEW'],400)
try {
  await savePermissions(['VENUE_VIEW','VENUE_OPEN','ORDER_VIEW','FINANCE_VIEW'])
  await manager('admin/venues/2/opening',{open:true},403,'PUT')
  await manager('admin/venues/1/opening',{open:true},200,'PUT')
  const financeReport = (await manager(overview+'?days=7')).report
  assert.ok(financeReport.finance)
  assert.ok(financeReport.latest.every(o=>o.amount!==undefined))
  assert.deepEqual(financeReport.courts.map(c=>c.id), [1])
  const orders = await manager('admin/reservations')
  assert.equal(orders.find(o=>o.reservationNo===reservationNo)?.amount,15)
  assert.ok(orders.every(o=>o.image==='badminton' && o.amount!==undefined))
  await savePermissions(['VENUE_VIEW','ORDER_VIEW'])
  await manager('admin/venues/1/opening',{open:true},403,'PUT')
  assert.ok((await manager('admin/reservations')).every(o=>o.amount===undefined && o.paymentNo===undefined))
  const restricted = (await manager(overview+'?days=7')).report
  assert.ok(!('finance' in restricted) && restricted.latest.every(o=>!('amount' in o)))
  await savePermissions([])
  await manager('admin/venues',undefined,403)
  await manager('admin/reservations',undefined,403)
  assert.equal((await manager(overview)).orderCount,null)
  assert.equal((await manager(overview+'?days=7')).report,null)
} finally {
  await savePermissions(original)
}
await setAccess(id,role,[])
assert.deepEqual(await list(),[])
assert.equal((await manager(overview)).orderCount,0)
const empty = (await manager(overview+'?days=7')).report
assert.deepEqual([empty.bookings,empty.courts,empty.latest],[[],[],[]])
await setAccess(id,'ADMIN',[])
await manager(overview,undefined,401)
const promoted = await authenticate()
await promoted(roles)
await setAccess(id,role,[2])
await promoted(roles,undefined,401)
await setStatus(id,'DISABLED')
await authenticate(401)
await setStatus(id,'ACTIVE')
const restored = await authenticate()
assert.deepEqual((await restored('admin/venues')).map(v=>v.id),[2])
await setStatus(id,'DISABLED')
console.log('PASS 工作台范围、学生隐私、账号启停、角色变更与会话失效、场地授权、财务权限及直接越权调用')

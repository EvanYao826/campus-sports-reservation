// 仅修改本测试新建的订单时间，将两笔真实预约先后移入签到窗口。
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {login,locationOf} from './client.mjs'
import {isolated} from './isolated.mjs'
const project=isolated(8191,'sports-review')
const stamp=Date.now()
const [admin,student]=await Promise.all([login('admin'),login('move'+stamp,true)])
const draft={name:'校准测试'+stamp,categoryId:1,location:'北区',indoor:true,image:null,description:'地址快照回归'}
const {id}=await admin('admin/venues',draft,201)
const path='admin/venues/'+id
const put=(suffix,data,code=204)=>admin(path+suffix,data,code,'PUT')
const north={latitude:31.2,longitude:121.4,radius:50}, south={latitude:30,longitude:120,radius:200}
await put('/checkin-area',{...north,revision:0})
await put('/opening',{open:true},200)
const day=new Date(Date.parse((await student('venues')).now.slice(0,10))+86400000).toISOString().slice(0,10)
async function book(hour) {
  const {venue}=await student('venues/'+id+'/availability?date='+day+'&minutes=60')
  const {reservationNo}=await student('reservations',{venueId:id,start:day+'T'+hour+':00:00',minutes:60,
    expectedAmount:0,...locationOf(venue)},201)
  assert.match(reservationNo,/^[0-9a-f]{32}$/)
  return reservationNo
}
const before=await book(10)
await put('/opening',{open:false},200)
const old=(await admin(path+'/settings')).details
await put('',{...old,location:'南区'},200)
await put('/checkin-area',{...south,revision:1})
await put('',{...old,description:'旧页面只修改简介'},409)
const current=(await admin(path+'/settings')).details
assert.equal(current.location,'南区')
assert.equal(current.revision,old.revision+1)
await put('/opening',{open:true},200)
const after=await book(14)
await put('/opening',{open:false},200)
const updates=(await student('notices/my')).filter(n=>n.kind==='LOCATION_UPDATED')
assert.deepEqual(updates.map(n=>n.reservationNo),[before])
const db=sql=>execFileSync('docker',['compose','-p',project,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports sports'],{input:sql})
for (const [no,location,correct,wrong] of [[before,'北区',north,south],[after,'南区',south,north]]) {
  const [order]=(await student('reservations/mine?no='+no)).items
  assert.equal(order.location,location)
  assert.equal(order.checkinRadius,correct.radius)
  db("UPDATE reservation SET start_time=NOW(),end_time=NOW()+INTERVAL 1 HOUR WHERE reservation_no='"+no+"';")
  const locate=(center,code)=>student('reservations/'+no+'/checkin',{
    latitude:center.latitude,longitude:center.longitude,accuracy:10},code,'PUT')
  await locate(wrong,409)
  assert.equal((await locate(correct,200)).checkinMethod,'LOCATION')
  db("UPDATE reservation SET start_time=NOW()-INTERVAL 1 HOUR,end_time=NOW() WHERE reservation_no='"+no+"';")
}
console.log('PASS 新旧订单详情、改址提醒、签到半径和两个中心分别验证')

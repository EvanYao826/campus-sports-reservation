// 在独立的 sports-venues 项目运行。会创建场地、账号和订单，临时变更并恢复角色权限。
import {locationOf} from './client.mjs'
import assert from 'node:assert/strict'
import { client, login } from './client.mjs'

import {isolated} from './isolated.mjs'
isolated(8182,'sports-venues')
const stamp=Date.now()
const admin=await login('admin'), student=await login('v'+stamp,true), guest=client()
const put=(actor,path,data,status=204)=>actor(path,data,status,'PUT')
const category={name:'测试分类'+stamp,image:'tennis'}
const cats='admin/categories', base='admin/venues'
await guest(cats,undefined,401)
await student(cats,undefined,401)
const {id:categoryId}=await admin(cats,category,201)
await admin(cats,category,409)
await put(admin,cats+'/'+categoryId,{...category,image:'campus'},200)
const draft={name:'测试场地'+stamp,categoryId,location:'测试区',indoor:false,image:null,description:'测试'}
const {id}=await admin(base,draft,201)
const path=base+'/'+id
const settings=()=>admin(path+'/settings')
const list=async()=> (await guest('venues')).items.filter(v=>v.id===id)
assert.equal((await list())[0].status,'CLOSED')
assert.equal((await list())[0].image,'campus')
await admin(cats+'/'+categoryId,undefined,409,'DELETE')
await put(admin,path,{...draft,image:'track'},409)
await put(admin,path,{...draft,image:'track',revision:0},200)
assert.equal((await list())[0].image,'track')
// 测试不经浏览器裁剪的直接上传。错误内容不得覆盖已保存的资料或配图。
const multipart = size => {
  const body=new FormData()
  body.append('details',new Blob([JSON.stringify({...draft,name:'不应保存'})],{type:'application/json'}))
  body.append('photo',new Blob([new Uint8Array(size)],{type:'image/jpeg'}),'test.jpg')
  return body
}
await put(admin,path,multipart(32),400)
await put(admin,path,multipart(1024*1024+1),413)
await put(admin,path,{...draft,image:'upload-other-venue',revision:1},400)
assert.equal((await settings()).details.name,draft.name)
assert.equal((await settings()).details.image,'track')
assert.equal((await settings()).schedule.weekly.length,7)
const today=(await guest('venues')).now.slice(0,10)
const day=n=>new Date(Date.parse(today)+n*86400000).toISOString().slice(0,10)
const schedule={revision:0,weekly:Array.from({length:7},(_,i)=>({weekDay:i+1,startTime:'08:00',endTime:'12:00'})),
  special:[{specialDate:day(1),startTime:null,endTime:null},{specialDate:day(2),startTime:'08:30',endTime:'11:00'}]}
const weekday=new Date(today).getUTCDay()||7
schedule.weekly.push({weekDay:weekday,startTime:'14:00',endTime:'15:00'},
  {weekDay:weekday,startTime:'15:00',endTime:'16:00'})
const policy={revision:0,advanceDays:10,minMinutes:30,maxMinutes:90,paymentMinutes:25,cancelMinutes:15}
const roles='admin/roles'
const original=(await admin(roles)).roles.find(r=>r.code==='VENUE_MANAGER').permissions
const grant=(permissions,status)=>put(admin,roles+'/VENUE_MANAGER/permissions',{permissions},status)
const staff={username:'vm'+stamp,password:'Sport123',role:'VENUE_MANAGER',venueIds:[id]}
await admin('admin/users/staff',staff,201)
const manager=await login(staff.username,false,'admin')
const rate={dayType:'ALL',startTime:'08:00',endTime:'09:00',effectiveDate:day(2),endDate:day(2),unitPrice:15.01}
const prices={revision:0,pricingType:'PAID',rates:[rate,{...rate,startTime:'09:00',endTime:'12:00',unitPrice:20}]}
try {
  const area={latitude:31.2,longitude:121.4,radius:100}
  await put(admin,path+'/opening',{open:true},409)
  await grant(['VENUE_CHECKIN'],400)
  await grant(['VENUE_VIEW','VENUE_CHECKIN'])
  await put(manager,base+'/1/checkin-area',area,403)
  await put(manager,base+'/checkin-areas',{...area,venueIds:[id]},403)
  await put(manager,path+'/checkin-area',{...area,revision:0})
  await put(admin,path+'/checkin-area',{...area,revision:0},409)
  await manager(path+'/checkin-area',undefined,204,'DELETE')
  await put(admin,path+'/opening',{open:true},409)
  await put(admin,path+'/checkin-area',{...area,revision:2})
  await put(admin,base+'/checkin-areas',{...area,venueIds:[id]},409)
  assert.equal((await admin(path+'/checkin-area/settings')).history.length,3)
  await grant(['VENUE_PRICE'],400)
  await grant(['VENUE_VIEW','VENUE_SCHEDULE'])
  await manager(cats,undefined,403)
  await manager(base+'/1/settings',undefined,403)
  await manager(base,draft,403)
  await put(manager,path,draft,403)
  await put(manager,path,multipart(32),403)
  await put(manager,path+'/policy',policy,403)
  await put(manager,base+'/1/schedule',schedule,403)
  await put(manager,path+'/prices',prices,403)
  await put(manager,path+'/schedule',schedule)
  await grant(['VENUE_VIEW','VENUE_PRICE'])
  await put(manager,path+'/schedule',schedule,403)
  await put(manager,base+'/1/prices',prices,403)
  await put(manager,path+'/prices',prices)
  await grant(['VENUE_VIEW'])
  await put(manager,path+'/prices',prices,403)
} finally { await grant(original) }
assert.equal((await list()).length,1)
assert.deepEqual((await list())[0].hours,['08:00–12:00','14:00–16:00'])
assert.equal((await list())[0].price,null)
await put(admin,path+'/schedule',{...schedule,weekly:[...schedule.weekly,schedule.weekly[0]]},400)
await put(admin,path+'/schedule',{...schedule,special:[...schedule.special,schedule.special[0]]},400)
await put(admin,path+'/prices',{...prices,rates:[rate,rate]},400)
await put(admin,path+'/prices',{...prices,rates:[{...rate,unitPrice:-1}]},400)
await put(admin,path+'/policy',{...policy,minMinutes:120},400)
await put(admin,path+'/policy',policy)
assert.deepEqual((await settings()).policy,{...policy,revision:1})
await put(admin,path+'/schedule',{...schedule,special:[]},409)
await put(admin,path+'/prices',prices,409)
await put(admin,path+'/policy',policy,409)
assert.equal((await settings()).schedule.special.length,2)
await put(admin,path+'/opening',{open:true},200)
const slots=async(n,mins=60,status=200)=>(await guest('venues/'+id+'/availability?date='+day(n)+'&minutes='+mins,undefined,status)).slots
const availability=async n=>(await guest('venues?date='+day(n)+'&minutes=60')).items.find(v=>v.id===id).availability
assert.equal(await availability(1),'当日休息')
assert.equal(await availability(2),'可预约')
assert.equal(await availability(3),'未定价')
assert.equal((await slots(1)).length,0)
assert.equal((await slots(2))[0].amount,17.51)
assert.equal((await slots(2))[0].start,day(2)+'T08:30:00')
assert.equal((await slots(3))[0].reason,'未定价')
await slots(11,60,400)
await slots(2,120,400)
let snapshot=locationOf((await list())[0])
const reserve=(amount,status=201)=>student('reservations',{...snapshot,venueId:id,start:day(2)+'T08:30:00',minutes:60,expectedAmount:amount},status)
await reserve(0,409)
await student('reservations',{...snapshot,venueId:id,start:day(2)+'T08:30:00',minutes:60,expectedAmount:17.51,
  expectedPaymentMinutes:10,expectedCancelMinutes:15},409)
await student('reservations',{...snapshot,venueId:id,start:day(2)+'T08:30:00',minutes:60,expectedAmount:17.51,
  expectedPaymentMinutes:25,expectedCancelMinutes:120},409)
const {reservationNo}=await reserve(17.51)
const order=async()=> (await student('reservations/my')).find(o=>o.reservationNo===reservationNo)
const initial=await order()
assert.equal(initial.checkinRadius,100)
assert.equal(initial.checkinDeadline,day(2)+'T08:45:00')
assert.equal((await admin(path+'/checkin-area/settings')).active,1)
await put(admin,path+'/opening',{open:false},200)
await admin(path+'/checkin-area',undefined,409,'DELETE')
await put(admin,path+'/checkin-area',{latitude:30,longitude:120,radius:200,revision:3})
assert.equal((await order()).checkinRadius,100)
await put(admin,path+'/opening',{open:true},200)
const left=Date.parse(initial.expireTime)-Date.parse((await guest('venues')).now)
assert.ok(left>24*60000 && left<=25*60000)
await student('payments/mock',{reservationNo,paymentNo:initial.paymentNo,success:true})
await put(admin,path+'/policy',{...policy,revision:1,cancelMinutes:10080})
await put(admin,path,{...draft,name:'更名'+stamp,location:'新区',revision:1},200)
await put(admin,path+'/prices',{revision:1,pricingType:'FREE',rates:[]})
assert.equal((await order()).cancelMinutes,15)
assert.equal((await order()).name,draft.name)
assert.equal((await order()).amount,17.51)
await put(student,'reservations/'+reservationNo+'/cancel',{expectedStatus:'CONFIRMED'},200)
assert.equal((await order()).paymentStatus,'REFUNDED')
assert.equal((await slots(2))[0].amount,0)
assert.equal((await order()).location,draft.location)
assert.equal((await admin('admin/orders/'+reservationNo)).order.location,draft.location)
assert.ok((await student('notices/my')).some(n=>n.reservationNo===reservationNo && n.kind==='LOCATION_UPDATED'))
await reserve(0,409)
const oldSnapshot=snapshot
snapshot={...oldSnapshot,expectedCheckinRevision:4}
await reserve(0,409)
snapshot={...oldSnapshot,expectedLocation:'新区'}
await reserve(0,409)
snapshot=locationOf((await list())[0])
const free=await reserve(0)
const freeBefore=(await student('reservations/mine?no='+free.reservationNo)).items[0]
assert.equal(freeBefore.status,'CONFIRMED')
assert.equal(freeBefore.name,'更名'+stamp)
assert.equal(freeBefore.amount,0)
assert.equal(freeBefore.location,'新区')
assert.equal((await student('reservations/my')).find(o=>o.reservationNo===free.reservationNo).checkinRadius,200)
await put(student,'reservations/'+free.reservationNo+'/cancel',{expectedStatus:'CONFIRMED'},409)
const split=['WEEKDAY','WEEKEND'].map((dayType,i)=>({...rate,dayType,effectiveDate:today,endDate:null,unitPrice:i+1}))
await put(admin,path+'/prices',{revision:2,pricingType:'PAID',rates:split})
await put(admin,path,{...draft,name:'收费后'+stamp,location:'新区',revision:2},200)
const freeAfter=await admin('admin/orders/'+free.reservationNo)
assert.equal(freeAfter.order.status,'CONFIRMED')
assert.equal(freeAfter.order.name,freeBefore.name)
assert.equal(freeAfter.order.amount,0)
assert.deepEqual(freeAfter.payments,[])
assert.equal((await list())[0].name,'收费后'+stamp)
console.log('PASS E02 免费预约改名调价后保留原名、零元和零支付单')
for (let i=3;i<=10;i++) {
  const d=new Date(day(i)).getUTCDay()
  assert.equal((await slots(i))[0].amount,d===6||d===0?2:1)
}
await put(admin,path+'/opening',{open:false},200)
const baseRate={...rate,effectiveDate:today,endDate:null}
await put(admin,path+'/prices',{revision:3,pricingType:'PAID',rates:[
  {...baseRate,startTime:'01:00',endTime:'02:00',unitPrice:1},
  {...baseRate,endTime:'12:00',unitPrice:30},
  {...baseRate,startTime:'14:00',endTime:'16:00',unitPrice:20}
]})
assert.equal((await list())[0].price,20)
await put(admin,path+'/schedule',{...schedule,revision:1,special:[{specialDate:today,startTime:'08:00',endTime:'12:00'}]})
assert.equal((await list())[0].price,30)
await put(admin,path+'/schedule',{...schedule,revision:2,special:[{specialDate:today,startTime:null,endTime:null}]})
assert.equal((await list())[0].price,null)
console.log('PASS 分类、图片、排期、特殊日期、角色授权、分段计价、有效期、预约规则与订单快照')

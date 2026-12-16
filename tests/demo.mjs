// Run against an isolated demo instance. Test accounts and order history persist.
import assert from 'node:assert/strict'
const base = process.env.SPORTS_URL || 'http://127.0.0.1:8180'
function client() {
  let cookie='', csrf=''
  return async (path, body, expected=200, method=body?'POST':'GET')=>{
    const form = body instanceof URLSearchParams
    const res = await fetch(base+'/api/'+path,{method,headers:{cookie,'X-CSRF-TOKEN':csrf,
      'Content-Type':form?'application/x-www-form-urlencoded':'application/json'},
      body:form?body.toString():JSON.stringify(body)})
    const next=res.headers.get('set-cookie')
    if(next) cookie=next.split(';')[0]
    const raw=await res.text()
    assert.equal(res.status,expected,path+' '+res.status+' '+raw)
    const data=raw?JSON.parse(raw):null
    if(data?.csrf) csrf=data.csrf
    return data
  }
}
const stamp = Date.now()
async function login(username,register=false) {
  const request=client()
  await request('auth/session')
  const password=register ? 'DemoTest81' : 'Sport123'
  if(register){
    const body={username,password,name:'测试学生',studentNo:username}
    await request('auth/register',body,201)
    await request('auth/register',body,409)
  }
  await request('auth/login',new URLSearchParams({username,password}),204)
  assert.equal((await request('auth/session')).user.username,username)
  return request
}
const [a,b,manager,admin] = await Promise.all([login('a'+stamp,true),login('b'+stamp,true),login('manager'),login('admin')])
assert.equal((await manager('admin/venues')).length,1)
assert.equal((await admin('admin/venues')).length,4)
await manager('admin/venues/2/opening',{open:false},403,'PUT')
await a('admin/reservations',undefined,403)
const today=(await a('venues')).now.slice(0,10)
const day=new Date(Date.parse(today)+7*86400000).toISOString().slice(0,10)
const book=(venueId,hour,expectedAmount=0)=>({venueId,start:day+'T'+hour+':00:00',minutes:60,expectedAmount})
const cancel=(user,no,expected=200)=>user('reservations/'+no+'/cancel',{},expected,'PUT')
const orders=user=>user('reservations/my')
const find=async(user,no)=>(await orders(user)).find(o=>o.reservationNo===no)
const race=async(left,right)=>{
  const results=await Promise.allSettled([left(),right()])
  const ok=results.filter(r=>r.status==='fulfilled')
  assert.equal(ok.length,1,JSON.stringify(results.map(r=>r.reason?.message)))
  assert.match(results.find(r=>r.status==='rejected').reason.message,/reservations 409/)
  return [ok[0].value.reservationNo,results[0].status==='fulfilled']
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
const paid=await a('reservations',book(1,14,15),201)
const order=await find(a,paid.reservationNo)
assert.equal(order.status,'PENDING_PAYMENT')
const attempt={...paid,paymentNo:order.paymentNo,success:false}
await b('payments/mock',attempt,404)
assert.equal((await a('payments/mock',attempt)).status,'FAILED')
assert.equal((await a('payments/mock',attempt)).status,'FAILED')
const retry=await find(a,paid.reservationNo)
assert.equal(retry.expireTime,order.expireTime)
assert.notEqual(retry.paymentNo,order.paymentNo)
const pay=()=>a('payments/mock',{...paid,paymentNo:retry.paymentNo,success:true})
assert.deepEqual((await Promise.all([pay(),pay()])).map(r=>r.status),['SUCCESS','SUCCESS'])
assert.equal((await find(a,paid.reservationNo)).status,'CONFIRMED')
assert.ok((await manager('admin/reservations')).every(o=>o.amount===undefined&&o.image==='badminton'))
await Promise.all([cancel(a,paid.reservationNo),cancel(a,paid.reservationNo)])
assert.equal((await find(a,paid.reservationNo)).paymentStatus,'REFUNDED')
await a('auth/logout',{},204)
await a('reservations/my',undefined,401)
console.log('PASS: auth, role scope, double booking, cross-court race, adjacent limits, price, payment retry, replay and refund')

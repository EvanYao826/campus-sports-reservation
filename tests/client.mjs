import assert from 'node:assert/strict'
const base = process.env.SPORTS_URL || 'http://127.0.0.1:8180'
export function client(portal='student',origin=base) {
  let cookie='', csrf=''
  return async (path, body, expected=200, method=body?'POST':'GET', server=origin)=>{
    if (portal==='admin' && path.startsWith('auth/')) path='admin/'+path
    const form = body instanceof URLSearchParams, upload = body instanceof FormData
    const res = await fetch(server+'/api/'+path,{method,headers:{cookie,'X-CSRF-TOKEN':csrf,
      ...(upload?{}:{'Content-Type':form?'application/x-www-form-urlencoded':'application/json'})},
      body:upload?body:form?body.toString():JSON.stringify(body)})
    const next=res.headers.get('set-cookie')
    if(next?.startsWith(portal.toUpperCase()+'_SESSION=')) cookie=next.split(';')[0]
    const raw=await res.text()
    assert.equal(res.status,expected,path+' '+res.status+' '+raw)
    const data=raw?JSON.parse(raw):null
    if(data?.csrf) csrf=data.csrf
    return data
  }
}
export async function login(username,register=false,portal=['admin','manager'].includes(username)?'admin':'student',origin=base) {
  const request=client(portal,origin)
  const initial=await request('auth/session')
  const password=register ? 'DemoTest81' : 'Sport123'
  if(register){
    assert.equal(initial.demoCodes,true,'注册回归仅允许在演示模式执行')
    const contact=username+'@example.test'
    const {demoCode:code}=await request('auth/code',{contact})
    assert.match(code,/^\d{6}$/)
    await request('auth/register',{contact,password,code},201)
    await request('auth/login',new URLSearchParams({username:contact,password}),204)
    assert.equal((await request('auth/session')).profileRequired,true)
    await request('auth/profile',{username,realName:'测试学生',studentNo:username,college:'体育学院',grade:'2026级'},204)
    assert.equal((await request('auth/session')).user.username,username)
    return request
  }
  await request('auth/login',new URLSearchParams({username,password}),204)
  assert.equal((await request('auth/session')).user.username,username)
  return request
}

export function locationOf(venue) {
  return {expectedLocation:venue.location,expectedCheckinRevision:venue.checkinRevision}
}

// 同一浏览器的两个入口共用 Cookie 集合。仅使用本地演示账号，不修改业务数据。
import assert from 'node:assert/strict'
const base = process.env.SPORTS_URL || 'http://127.0.0.1:8180'
const cookies = new Map()
const student = { path:'/api', name:'STUDENT_SESSION' }
const admin = { path:'/api/admin', name:'ADMIN_SESSION' }

async function request(portal, path, status, body, csrf=portal.csrf, jar=cookies) {
  const cookie = [...jar].map(([name,value])=>name+'='+value).join('; ')
  const res = await fetch(base+portal.path+path,{
    headers:{cookie, ...(body ? {'X-CSRF-TOKEN':csrf} : {})},
    method:body ? 'POST':'GET', body
  })
  assert.equal(res.status,status,portal.path+path+' '+res.status)
  for (const header of res.headers.getSetCookie()) {
    const [,name,value] = header.match(/^([^=]+)=([^;]*)/)
    assert.equal(name,portal.name)
    assert.ok(header.includes('Path='+portal.path+';'))
    assert.match(header,/HttpOnly/i)
    assert.match(header,/SameSite=Lax/i)
    if (value) cookies.set(name,value)
    else cookies.delete(name)
  }
  if (res.ok && path==='/auth/session') {
    const data = await res.json()
    portal.csrf = data.csrf
    return data.user?.username ?? null
  }
}
const check = async (portal,user) => assert.equal(await request(portal,'/auth/session',200),user)
const login = (portal,username,status=204) => request(portal,'/auth/login',status,new URLSearchParams({username,password:'Sport123'}))
const logout = portal => request(portal,'/auth/logout',204,'{}')

await Promise.all([check(student,null),check(admin,null)])
assert.equal(cookies.size,2)
await login(admin,'student',401)
await login(student,'admin',401)
await login(student,'manager',401)
await Promise.all([check(student,null),check(admin,null)])
const before = new Map(cookies)
await Promise.all([login(student,'student'),login(admin,'admin')])
for (const [key,value] of before) assert.notEqual(cookies.get(key),value)
await Promise.all([check(student,'student'),check(admin,'admin')])
await request(student,'/reservations/my',200)
await request(admin,'/overview',200)
for (const [one,other] of [[admin,student],[student,admin]]) {
  await request(one,'/auth/logout',403,'{}',other.csrf)
  await request(one,'/auth/session',403,undefined,undefined,new Map([[one.name,cookies.get(other.name)]]))
}
await logout(admin)
await check(student,'student')
await check(admin,null)
await login(admin,'manager')
await check(admin,'manager')
await request(admin,'/roles',403)
await logout(student)
await check(student,null)
await check(admin,'manager')
await logout(admin)
console.log('PASS 同站双端登录、角色限制、Cookie 轮换、CSRF 隔离与独立退出')

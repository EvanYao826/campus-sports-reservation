// 请在隔离的演示环境运行，不向真实邮箱和手机发送验证码。
import assert from 'node:assert/strict'
import {client} from './client.mjs'

const stamp=Date.now().toString()
const password='SignupTest81'
const profile={username:'小球员'+stamp, realName:'李同学',studentNo:stamp,college:'计算机学院',grade:'2026级'}
const visitor=async()=>{
  const req=client()
  const s=await req('auth/session')
  assert.equal(s.demoCodes,true)
  return req
}
const login=async(req,username)=>{
  await req('auth/login',new URLSearchParams({username,password}),204)
  return req('auth/session')
}
const a=await visitor(), b=await visitor()
await a('auth/code',{contact:'invalid'},400)
await a('auth/register',{username:profile.username,password,name:profile.realName,studentNo:stamp},400)
await b('auth/profile',profile,401)
for (const contact of ['139'+stamp.slice(-8), 'test'+stamp+'@example.test']){
  const {demoCode:code}=await a('auth/code',{contact})
  assert.match(code,/^\d{6}$/)
  await a('auth/code',{contact},429)
  // E01 额外提交的角色不能改变学生注册流程。
  const body={contact,code,password,role:'ADMIN'}
  await b('auth/register',body,400)
  await a('auth/register',{...body,code:'wrong'},400)
  await a('auth/register',{...body,contact:'other@example.test'},400)
  await a('auth/register',body,201)
  await a('auth/register',body,400)
  await a('auth/code',{contact},409)
  const pending=await login(a,contact)
  assert.equal(pending.profileRequired,true)
  assert.equal(pending.user,null)
  await a('reservations/my',undefined,403)
  await a('activities',{},403)
  await a('auth/logout',{},204)
  await a('auth/session')
  assert.equal((await login(a,contact)).profileRequired,true)
  assert.equal((await login(b,contact)).profileRequired,true)
  await a('auth/profile',{...profile,grade:''},400)
  await a('auth/profile',{...profile,username:profile.realName},400)
  if (contact.includes('@')){
    await a('auth/profile',profile,409)
    profile.username+='乙'
    await a('auth/profile',profile,409)
    profile.studentNo+='B'
  }
  await a('auth/profile',{...profile,role:'ADMIN'},204)
  const active=await a('auth/session')
  assert.equal(active.profileRequired,false)
  assert.deepEqual(Object.keys(active.user).sort(),['id','role','username'])
  assert.equal(active.user.username,profile.username)
  assert.equal(active.user.role,'STUDENT')
  await a('auth/profile',{...profile,realName:'改名'},403)
  await b('auth/profile',{...profile,realName:'改名'},409)
  for (const req of [a,b]){
    await req('auth/logout',{},204)
    await req('auth/session')
  }
  for(const loginName of [profile.username,contact]){
    assert.equal((await login(a,loginName)).user.username,profile.username)
    await a('auth/logout',{},204)
    await a('auth/session')
  }
}
const contact='limit'+stamp+'@example.test'
const {demoCode:code}=await a('auth/code',{contact})
for(let i=0;i<5;i++) await a('auth/register',{contact,code:'wrong',password},400)
await a('auth/register',{contact,code,password},400)
console.log('PASS 手机号、邮箱、验证码限流与失效、未完成资料续填、多人会话锁定、隐私及登录')

const one=await visitor(), two=await visitor()
await login(one,profile.username)
await login(two,profile.username)
const replacement='UpdatedPass91'
const update=(current,replacement,status)=>one('auth/password',{current,replacement},status,'PUT')
await update('OldWrong',replacement,400)
await update(password,password,400)
await update(password,replacement,204)
for (const req of [one,two]) await req('reservations/my',undefined,401)
const fresh=await visitor()
await fresh('auth/login',new URLSearchParams({username:profile.username,password}),401)
await fresh('auth/login',new URLSearchParams({username:profile.username,password:replacement}),204)
console.log('PASS 学生改密、旧密码失效、不同设备旧会话失效')

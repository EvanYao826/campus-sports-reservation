// Two local app processes sharing the isolated sports-check database and Redis.
import assert from 'node:assert/strict'
import {client} from './client.mjs'

const first=process.env.SPORTS_URL
const second=process.env.SPORTS_PEER_URL
for(const url of [first,second]) assert.match(url || '',/^http:\/\/127\.0\.0\.1:\d+$/)
assert.notEqual(first,second)

const browser=client()
const peer=(path,body,status=200,method=body?'POST':'GET')=>browser(path,body,status,method,second)
assert.equal((await browser('auth/session')).demoCodes,true)
const other=client()
assert.equal((await other('auth/session',undefined,200,'GET',second)).demoCodes,true)
const stamp=Date.now()
const contact='peer'+stamp+'@example.test'
const password='TestOnly841'
const {demoCode:code}=await browser('auth/code',{contact})
assert.match(code,/^\d{6}$/)
await peer('auth/code',{contact},429)
await other('auth/register',{contact,code,password},400)
await peer('auth/register',{contact,code,password},201)
await browser('auth/register',{contact,code,password},400)
await browser('auth/login',new URLSearchParams({username:contact,password}),204)
assert.equal((await peer('auth/session')).profileRequired,true)
const username='peer'+stamp
await peer('auth/profile',{username,realName:'测试同学',studentNo:username,college:'计算机学院',grade:'2026级'},204)
assert.equal((await browser('auth/session')).user.username,username)
await peer('auth/logout',{},204)
assert.equal((await browser('auth/session')).user,null)

const locked='locked'+stamp+'@example.test'
const wrong=await browser('auth/code',{contact:locked})
for(let i=0;i<5;i++){
  const reply=await (i%2?browser:peer)('auth/register',{contact:locked,code:'wrong',password},400)
  assert.match(reply.message,i===4?/错误次数过多/:/验证码错误/)
}
await browser('auth/register',{contact:locked,code:wrong.demoCode,password},400)
await peer('auth/code',{contact:locked},429)

async function race(path,body,loserStatus){
  const results=await Promise.allSettled([browser(path,body,path==='auth/code'?200:201),
    peer(path,body,path==='auth/code'?200:201)])
  const won=results.filter(r=>r.status==='fulfilled')
  assert.equal(won.length,1)
  assert.match(results.find(r=>r.status==='rejected').reason.message,new RegExp(path+' '+loserStatus+' '))
  return won[0].value
}
const address='race'+stamp+'@example.test'
const winner=await race('auth/code',{contact:address},429)
await race('auth/register',{contact:address,code:winner.demoCode,password},400)
console.log('PASS 双实例共用会话、验证码、发送冷却与错误次数，竞争发送和消费均只有一方成功')

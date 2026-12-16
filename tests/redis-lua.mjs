// Run with the isolated sports-check Redis. Each test key has a unique prefix and short TTL.
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {randomUUID} from 'node:crypto'
import {readFileSync} from 'node:fs'
import {setTimeout as delay} from 'node:timers/promises'

const prefix='sports:test:'+randomUUID()+':'
const redis=(...args)=>execFileSync('docker',['compose','-p','sports-check','exec','-T','redis',
  'redis-cli','--raw',...args.map(String)],{encoding:'utf8'}).trim()
const script=name=>readFileSync(new URL('../campus-sports-backend/src/main/resources/redis/'+name+'.lua',import.meta.url),'utf8')
const reserveScript=script('reserve-code')
const finishScript=script('finish-code')
const consumeScript=script('consume-code')
const cooldown=prefix+'cooldown', challenge=prefix+'challenge', ip=prefix+'ip'
const reserve=(id,window=ip)=>redis('EVAL',reserveScript,3,cooldown,window,challenge,id,60,600,30)
const finish=(id,...details)=>redis('EVAL',finishScript,2,cooldown,challenge,id,...details)
const consume=code=>redis('EVAL',consumeScript,1,challenge,'session',code,5)
const ttl=key=>Number(redis('TTL',key))

assert.equal(reserve('failed'),'0')
assert.ok(ttl(cooldown)>50 && ttl(cooldown)<=60)
assert.ok(ttl(ip)>590 && ttl(ip)<=600)
assert.equal(finish('failed'),'1')
assert.equal(ttl(cooldown),-2)
assert.equal(redis('ZCARD',ip),'1')
assert.equal(reserve('latest'),'0')
assert.equal(finish('latest','session','digest',300),'1')
assert.equal(finish('failed'),'0')
assert.equal(finish('failed','session','old',300),'0')
assert.equal(redis('GET',cooldown),'latest')
assert.equal(redis('HGET',challenge,'code'),'digest')
assert.ok(ttl(challenge)>290 && ttl(challenge)<=300)
const expiry=redis('PEXPIRETIME',challenge)
assert.equal(consume('wrong'),'-1')
assert.equal(redis('PEXPIRETIME',challenge),expiry)
redis('PEXPIRE',challenge,100)
await delay(160)
assert.equal(consume('digest'),'0')
assert.equal(redis('EXISTS',challenge),'0')
assert.equal(reserve('blocked'),'1')

// Use the Redis clock to simulate the exact sliding-window limit without sending messages.
const full=prefix+'window'
const [sec,us]=redis('TIME').split('\n').map(Number)
const now=sec*1000+Math.floor(us/1000)
redis('ZADD',full,...Array.from({length:30},(_,i)=>[now,'r'+i]).flat())
redis('EXPIRE',full,60)
const another=id=>redis('EVAL',reserveScript,3,prefix+'new',full,prefix+'other',id,60,600,30)
assert.equal(another('denied'),'2')
redis('ZADD',full,now-600001,'r0')
assert.equal(another('allowed'),'0')
assert.equal(redis('ZCARD',full),'30')
console.log('PASS TTL、过期失效、失败释放与迟到发送隔离、IP 滑动窗口上限')

import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {randomUUID} from 'node:crypto'
import {client, login} from './client.mjs'
import {isolated} from './isolated.mjs'

const project=isolated(8191,'sports-review')
const guest=client(), admin=await login('admin'), manager=await login('manager')
const endpoint='admin/announcements'
const {now}=await guest('auth/session')
const at=seconds=>new Date(Date.parse(now+'Z')+seconds*1000).toISOString().slice(0,19)
const title='公告测试'+randomUUID()
const draft={title,category:'场地维护',cover:'campus',content:'第一行\n第二行',status:'DRAFT',pinned:true}
const current=async()=> (await admin(endpoint)).find(a=>a.title===title)
await guest(endpoint,undefined,401)
await manager(endpoint,undefined,403)
await manager(endpoint,draft,403)
for(const input of [{category:'未知'},{cover:'invalid'},{title:' '},{content:''},{expiresAt:at(-60)},
                     {publishTime:at(900),expiresAt:at(800)}]) {
  await admin(endpoint,{...draft,...input},400)
}
await admin(endpoint,draft,201)
try {
  const item=await current()
  const path=endpoint+'/'+item.id
  const publicPath='announcements/'+item.id
  const hidden=async()=>{
    assert.ok(!(await guest('announcements')).some(a=>a.id===item.id))
    await guest(publicPath,undefined,404)
  }
  await hidden()
  const schedule={...item,status:'PUBLISHED',publishTime:at(600)}
  await admin(path,schedule,204,'PUT')
  await hidden()
  await admin(path,schedule,409,'PUT')
  const setWindow=(start,end)=>execFileSync('docker',['compose','-p',project,'exec','-T','db','sh','-c',
    'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports sports'],{input:
      `UPDATE sys_notice SET publish_time=NOW() - INTERVAL ${start} MINUTE, expires_at=NOW() + INTERVAL ${end} MINUTE WHERE id=${item.id};`})
  setWindow(2,1)
  assert.equal((await guest(publicPath)).id,item.id)
  setWindow(2,0)
  await hidden()
  const scheduled=await current()
  await admin(path,{...scheduled,publishTime:null,expiresAt:at(1800)},204,'PUT')
  const published=await current()
  assert.equal((await guest(publicPath)).content,draft.content)
  assert.equal((await guest('announcements'))[0].id,item.id)
  await admin(path+'?revision='+published.revision,undefined,409,'DELETE')
  await admin(path+'/withdraw?revision='+published.revision,undefined,204,'PUT')
  await hidden()
  const withdrawn=await current()
  await admin(path+'?revision='+withdrawn.revision,undefined,204,'DELETE')
  assert.equal(await current(),undefined)
  console.log('PASS 公告权限、草稿、定时、到期、冲突、发布、详情可见性、撤下和删除')
} finally {
  let row=await current()
  if(row?.status==='PUBLISHED') {
    await admin(endpoint+'/'+row.id+'/withdraw?revision='+row.revision,undefined,204,'PUT')
    row=await current()
  }
  if(row) await admin(endpoint+'/'+row.id+'?revision='+row.revision,undefined,204,'DELETE')
}

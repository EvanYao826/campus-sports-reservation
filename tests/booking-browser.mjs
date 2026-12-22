// 仅在独立回归实例运行。需要 Playwright Core 和 Chromium。
import assert from 'node:assert/strict'
import { isolated } from './isolated.mjs'
import { login, locationOf } from './client.mjs'
import { createRequire } from 'node:module'
isolated(8191,'sports-review')
const {chromium}=createRequire(import.meta.url)('playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH})
try {
  const context=await browser.newContext()
  const page=await context.newPage()
  page.setDefaultTimeout(12000)
  const errors=[]
  page.on('pageerror',e=>errors.push(e.message))
  const home=process.env.SPORTS_URL+'/#/'
  await page.goto(home)
  await page.locator('.account .primary').click()
  await page.getByRole('button',{name:'学生',exact:true}).click()
  await page.locator('.auth-form form button').click()
  await page.locator('.account .user').waitFor()
  for(const lose of [false,true]) {
    await page.goto(home)
    await page.locator('.venues article').filter({hasText:'南区篮球场'}).locator('.primary').click()
    await page.locator('.days button').nth(lose?2:1).click()
    await page.locator('.slots button:enabled').first().click()
    let release, committed
    const wait=new Promise(resolve=>{release=resolve})
    const response=new Promise(resolve=>{committed=resolve})
    let submissions=0
    await page.route('**/api/reservations',async route=>{
      submissions++
      const result=await route.fetch()
      committed([result.status(),await result.json()])
      await wait
      if(lose) await route.abort()
      else await route.fulfill({response:result})
    })
    await page.locator('.booking .confirm .primary').click()
    const [status,{reservationNo}]=await response
    assert.equal(status,201)
    assert.equal(await page.locator('.booking .days button:enabled,.booking .durations button:enabled,.booking .slots button:enabled').count(),0)
    await page.keyboard.press('Escape')
    assert.ok(await page.locator('.booking').isVisible())
    release()
    if(lose) {
      await page.getByText('查看我的预约',{exact:true}).click()
    } else {
      await page.waitForURL('**/#/orders?no='+reservationNo)
      await page.locator('.record-fold').filter({hasText:reservationNo}).waitFor({state:'attached'})
      await page.locator('.el-dialog__headerbtn:visible').first().click()
    }
    const row=page.locator('#order-'+reservationNo)
    await row.waitFor()
    assert.equal(submissions,1)
    await row.getByText('取消预约',{exact:true}).click()
    await page.getByText('确认取消',{exact:true}).click()
    await row.getByText('已取消',{exact:true}).waitFor()
    await page.unroute('**/api/reservations')
  }
  await page.goto(home)
  await page.locator('.venues article').filter({hasText:'综合馆羽毛球场'}).locator('.primary').click()
  await page.locator('.days button').nth(2).click()
  await page.locator('.slots button:enabled').first().click()
  await page.locator('.booking .confirm .primary').click()
  await page.waitForURL('**/#/orders?no=*')
  const no=page.url().split('no=')[1]
  await page.locator('.el-dialog__headerbtn:visible').first().click()
  const row=page.locator('#order-'+no)
  await row.getByText('取消预约',{exact:true}).click()
  await page.getByText('确认取消',{exact:true}).waitFor()
  const peer=await context.newPage()
  peer.setDefaultTimeout(12000)
  await peer.goto(home+'orders')
  await peer.locator('#order-'+no).getByText('去支付').click()
  await peer.getByText('模拟支付成功',{exact:true}).click()
  await peer.locator('#order-'+no).getByText('已支付',{exact:true}).waitFor()
  await page.bringToFront()
  await page.getByText('确认取消',{exact:true}).click()
  await page.getByText(/预约状态已变化/).waitFor()
  await row.getByText('已支付',{exact:true}).waitFor()
  await row.getByText('取消预约',{exact:true}).click()
  await page.getByText(/本次将全额模拟退款/).waitFor()
  await page.getByText('确认取消',{exact:true}).click()
  await row.getByText('已全额退款',{exact:true}).waitFor()
  console.log('PASS 双标签页支付后旧取消被拦截，再次确认全额退款')

  const admin=await login('admin'), student=await login('student')
  const day=new Date(Date.parse((await student('venues')).now.slice(0,10))+4*86400000).toISOString().slice(0,10)
  const {venue,slots}=await student('venues/1/availability?date='+day+'&minutes=60')
  const slot=slots.find(s=>!s.reason && s.amount>0)
  const {reservationNo}=await student('reservations',{...locationOf(venue),venueId:1,
    start:slot.start,minutes:60,expectedAmount:slot.amount},201)
  await page.goto(home+'orders')
  await page.reload()
  const retryRow=page.locator('#order-'+reservationNo)
  await retryRow.getByText('去支付').click()
  async function attempt(label,status) {
    const response=page.waitForResponse(r=>r.url().endsWith('/api/payments/mock'))
    await page.getByText(label,{exact:true}).click()
    const r=await response
    assert.equal((await r.json()).status,status)
    return r.request().postDataJSON().paymentNo
  }
  const path='admin/orders/'+reservationNo
  const deadline=(await admin(path)).order.expireTime
  const first=await attempt('模拟支付失败','FAILED')
  assert.equal((await admin(path)).order.expireTime,deadline)
  assert.notEqual(await attempt('模拟支付成功','SUCCESS'),first)
  assert.deepEqual((await admin(path)).payments.map(p=>p.status),['SUCCESS','FAILED'])
  await retryRow.getByText('取消预约').click()
  await page.getByText(/本次将全额模拟退款/).waitFor()
  await admin(path+'/cancel',{expectedStatus:'CONFIRMED',refund:'NONE',reason:'跨端取消测试'},200,'PUT')
  await page.getByText('确认取消',{exact:true}).click()
  await page.getByText(/预约此前已取消，已支付，不退款/).waitFor()
  await retryRow.getByText('已支付，不退款',{exact:true}).waitFor()
  assert.equal((await admin(path)).order.refundNo,undefined)
  console.log('PASS 弹窗内换单重试、管理员先取消不退款的结果提示')

  const next=await student('reservations',{...locationOf(venue),venueId:1,
    start:slot.start,minutes:60,expectedAmount:slot.amount},201)
  const pending=(await student('reservations/mine?no='+next.reservationNo)).items[0]
  await student('payments/mock',{...next,paymentNo:pending.paymentNo,success:true})
  const reason='跨页退款'+Date.now()
  await admin('admin/orders/'+next.reservationNo+'/cancel',
    {expectedStatus:'CONFIRMED',refund:'FULL',simulateFailure:true,reason},200,'PUT')
  const {refundNo}=(await admin('admin/orders/'+next.reservationNo)).order
  await page.goto(home+'notices')
  const message=page.locator('.notice').filter({hasText:reason})
  const beforeRead=page.waitForResponse(r=>r.url().endsWith('/read'))
  await page.route('**/api/notices/*/read',async route=>{
    await admin('admin/refunds/'+refundNo+'/retry',{},200,'PUT')
    await route.continue()
  },{times:1})
  await message.click()
  assert.equal((await beforeRead).status(),409)
  await message.getByText('模拟退款已到账').waitFor()
  await message.getByText('未读',{exact:true}).waitFor()
  const afterRead=page.waitForResponse(r=>r.url().endsWith('/read'))
  await message.click()
  assert.equal((await afterRead).status(),204)
  await page.getByText(/已全额退款/).first().waitFor()
  await page.locator('.el-dialog__headerbtn:visible').first().click()
  await message.getByText('未读',{exact:true}).waitFor({state:'detached'})
  console.log('PASS 旧消息已读冲突，刷新后到账提醒仍未读')
  await page.locator('.notice').filter({hasText:'审核通过'}).first().click()
  await page.locator('.activity-info').waitFor()
  assert.equal(await page.locator('.record-fields').count(),0)
  await page.locator('.el-dialog__headerbtn:visible').first().click()
  console.log('PASS 活动消息打开活动详情')

  // 固定服务端时刻，验证开场前、签到边界和结束时的标签与分组。
  const stamp=minutes=>new Date(Date.UTC(2030,0,1,12,minutes)).toISOString().slice(0,19)
  const sample=(reservationNo,start,signed=false)=>({
    reservationNo,name:reservationNo,start:stamp(start),endTime:stamp(start+60),checkinDeadline:stamp(start+15),
    checkinTime:signed?stamp(-1):undefined,status:'CONFIRMED',amount:0,location:'北区',image:'tennis'
  })
  await page.route('**/api/reservations/mine',route=>route.fulfill({json:{
    now:stamp(0),items:[sample('future',16),sample('due',15),sample('early',10,true),
      sample('active',0,true),sample('late',-15),sample('ended',-60)]
  }}))
  await page.goto(home+'orders')
  await page.setViewportSize({width:390,height:844})
  for (const [tab,expected] of [
    ['即将到场',{future:'已预约',due:'待签到',early:'已签到'}],
    ['进行中',{active:'已签到',late:'待补签'}],
    ['历史订单',{ended:'场馆核实中'}]
  ]) {
    await page.getByRole('button',{name:tab,exact:true}).click()
    await page.locator('#order-'+Object.keys(expected)[0]).waitFor()
    assert.equal(await page.locator('.booking-row').count(),Object.keys(expected).length)
    for(const [key,label] of Object.entries(expected)) assert.equal(await page.locator('#order-'+key+' .tag').innerText(),label)
    assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth))
  }
  await page.unroute('**/api/reservations/mine')
  await page.setViewportSize({width:1360,height:850})
  console.log('PASS 手机视口订单分组与签到标签边界')
  await page.goto(home+'admin/venues')
  await page.getByRole('button',{name:'系统管理员',exact:true}).click()
  await page.locator('.admin-login form button').click()
  await page.locator('.venue-admin').waitFor()
  await peer.goto(home+'admin/venues')
  const dates=locator=>locator.evaluateAll(inputs=>inputs.map(i=>i.value))
  const year=2100+Math.floor(Math.random()*7000)
  for (const [tab,date] of [[page,year+'-01-02'],[peer,year+'-01-03']]) {
    await tab.locator('.court').filter({hasText:'体育馆乒乓球室'}).getByText('开放日历').click()
    await tab.getByText('添加日期',{exact:true}).click()
    await tab.getByLabel('特殊日期',{exact:true}).last().fill(date)
  }
  await page.getByRole('button',{name:'保存',exact:true}).click()
  await page.getByText('已保存开放日历').waitFor()
  await peer.getByRole('button',{name:'保存',exact:true}).click()
  await peer.locator('.current-config').waitFor()
  const saved=await dates(peer.locator('.current-config input[type=date]'))
  const draft=await dates(peer.locator('form > .calendar input[type=date]'))
  assert.ok(saved.includes(year+'-01-02') && !saved.includes(year+'-01-03'))
  assert.ok(draft.includes(year+'-01-03') && !draft.includes(year+'-01-02'))
  await peer.getByText('放弃草稿，载入最新值').click()
  assert.deepEqual(await dates(peer.locator('form > .calendar input[type=date]')),saved)
  console.log('PASS 两页编辑日历，旧版本保留草稿并显示最新值')
  await peer.getByRole('button',{name:'取消',exact:true}).click()
  const {id}=await admin('admin/venues',{categoryId:1,name:'资料冲突'+year,location:'北区',
    indoor:true,description:'原始简介',image:null},201)
  for (const tab of [page,peer]) {
    await tab.reload()
    await tab.locator('.court').filter({hasText:'资料冲突'+year}).getByText('编辑资料').click()
    await tab.getByLabel('场地位置').waitFor()
  }
  await page.getByLabel('场地位置').fill('南区')
  await peer.getByLabel('场地简介').fill('只更新简介')
  await page.getByRole('button',{name:'保存',exact:true}).click()
  await page.getByText('已保存场地资料').waitFor()
  await peer.getByRole('button',{name:'保存',exact:true}).click()
  await peer.locator('.current-config').getByText(/南区/).waitFor()
  assert.equal(await peer.getByLabel('场地简介').inputValue(),'只更新简介')
  await peer.getByText('已核对，继续编辑草稿').click()
  assert.equal(await peer.getByLabel('场地位置').inputValue(),'南区')
  await peer.getByRole('button',{name:'保存',exact:true}).click()
  await peer.getByText('已保存场地资料').waitFor()
  const details=(await admin('admin/venues/'+id+'/settings')).details
  assert.equal(details.location,'南区')
  assert.equal(details.description,'只更新简介')
  console.log('PASS 两页分别编辑位置和简介，保留草稿并合并未修改的最新字段')
  const photo=await page.evaluate(()=>{
    const canvas=document.createElement('canvas')
    canvas.width=960
    canvas.height=540
    return canvas.toDataURL('image/jpeg').split(',')[1]
  })
  const upload=revision=>{
    const data=new FormData()
    data.append('details',new Blob([JSON.stringify({...details,revision})],{type:'application/json'}))
    data.append('photo',new Blob([Buffer.from(photo,'base64')],{type:'image/jpeg'}),'venue.jpg')
    return data
  }
  await admin('admin/venues/'+id,upload(details.revision-1),409,'PUT')
  assert.equal((await admin('admin/venues/'+id+'/settings')).details.image,null)
  await admin('admin/venues/'+id,upload(details.revision),200,'PUT')
  assert.match((await admin('admin/venues/'+id+'/settings')).details.image,/^upload-/)
  console.log('PASS 场地配图上传也按资料版本防止覆盖')
  assert.deepEqual(errors,[])
  console.log('PASS 慢响应、锁定选择、正确回执、丢失响应后查单，无重复提交')
} finally { await browser.close() }

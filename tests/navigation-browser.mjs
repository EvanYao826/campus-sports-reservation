// 仅在独立的 sports-review 服务器运行，使用真实接口验证访客与两种后台角色。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { isolated } from './isolated.mjs'
import { login as studentSession, locationOf } from './client.mjs'

isolated(8191,'sports-review')
const {chromium}=createRequire(import.meta.url)('playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH})
const home=process.env.SPORTS_URL+'/#/'
const errors=[]
const button=(page,name)=>page.getByRole('button',{name,exact:true})
const link=(page,name)=>page.getByRole('link',{name,exact:true})
const fits=async page=>assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),page.url())
async function open(width) {
  const page=await browser.newPage({viewport:{width,height:844}})
  page.setDefaultTimeout(12000)
  page.on('pageerror',e=>errors.push(e.message))
  page.on('response',r=>{if(r.status()>=400) errors.push([r.status(),r.url()])})
  return page
}
async function login(page,role) {
  await page.goto(home+'admin/login')
  await button(page,role).click()
  await page.locator('.admin-login form button').click()
  await page.locator('.report-form').waitFor()
}

try {
  const student=await open(390)
  let submissions=0
  student.on('request',r=>{if(r.url().endsWith('/api/reservations') && r.method()==='POST') submissions++})
  await student.goto(home)
  const court=student.locator('.venues article').filter({hasText:'综合馆羽毛球场'})
  await button(court,'查看时段').click()
  await student.locator('.days button').nth(3).click()
  await student.locator('.slots button:enabled').first().click()
  const selection=()=>student.locator('.booking .picked').allTextContents()
  const picked=await selection()
  assert.equal(picked.length,3)
  await button(student,'登录后预约').click()
  await button(student,'学生').click()
  const recheck=student.waitForResponse(r=>r.url().includes('/venues/1/availability?'))
  await student.locator('.auth-form form button').click()
  assert.equal((await recheck).status(),200)
  await student.locator('.slots .picked').waitFor()
  assert.deepEqual(await selection(),picked)
  assert.equal(submissions,0)
  await fits(student)
  await button(student,'提交预约').click()
  await student.waitForURL('**/#/orders?no=*')
  assert.equal(submissions,1)
  const row=student.locator('#order-'+student.url().split('no=')[1])
  await student.locator('.el-dialog__headerbtn:visible').first().click()
  await row.getByText('去支付').click()
  await student.getByText('模拟支付成功',{exact:true}).click()
  await row.getByText('已支付',{exact:true}).waitFor()
  await row.getByText('取消预约',{exact:true}).click()
  await student.getByText('确认取消',{exact:true}).click()
  await row.getByText('已全额退款',{exact:true}).waitFor()
  await student.reload()
  await row.getByText('已全额退款',{exact:true}).waitFor()
  await fits(student)
  await student.goto(home+'activities')
  await link(student,'申报活动').waitFor()
  await button(student,'校园公告').click()
  await student.locator('.announcements').waitFor()
  assert.equal(await link(student,'申报活动').count(),0)
  console.log('PASS 手机视口访客选场、登录复查、确认预约、付款、取消、刷新查退款和公告切换')

  const guest=await open(390)
  const peer=await studentSession('student')
  const today=(await peer('venues')).now.slice(0,10)
  const day=n=>new Date(Date.parse(today)+n*86400000).toISOString().slice(0,10)
  await guest.goto(home)
  await button(guest.locator('.venues article').filter({hasText:'南区篮球场'}),'查看时段').click()
  // 让第 5 天的真实响应晚于第 6 天，确认不会清空新选择。
  const stale='**/venues/2/availability?date='+day(5)+'&minutes=60'
  let release
  const hold=new Promise(resolve=>{release=resolve})
  await guest.route(stale,async route=>{
    const response=await route.fetch()
    await hold
    await route.fulfill({response})
  })
  const slow=guest.waitForRequest(stale)
  await guest.locator('.days button').nth(5).click()
  await slow
  const latest=guest.waitForResponse('**/venues/2/availability?date='+day(6)+'&minutes=60')
  await guest.locator('.days button').nth(6).click()
  const {venue,slots}=await (await latest).json()
  const slot=slots.find(s=>s.start.slice(11,16)==='14:00' && !s.reason)
  assert.ok(slot)
  await button(guest.locator('.slots'),'14:00').click()
  const late=guest.waitForResponse(stale)
  release()
  await (await late).finished()
  const booking=await peer('reservations',{venueId:2,start:slot.start,minutes:60,expectedAmount:0,...locationOf(venue)},201)
  try {
    assert.equal(await guest.locator('.slots .picked').textContent(),'14:00')
    await button(guest,'登录后预约').click()
    await button(guest,'学生').click()
    await guest.locator('.auth-form form button').click()
    await guest.getByText('原时段已不可用，请重新选择').waitFor()
    assert.ok(await button(guest,'提交预约').isDisabled())
    assert.ok(await guest.locator('.slots button').filter({hasText:'14:30'}).isDisabled())
    assert.ok(await button(guest.locator('.slots'),'15:00').isEnabled())
  } finally {
    await peer('reservations/'+booking.reservationNo+'/cancel',{expectedStatus:'CONFIRMED'},200,'PUT')
  }
  console.log('PASS 日期响应乱序、登录后原时段失效、半小时交叉冲突和相邻时段可选')

  const admin=await open(1360)
  await login(admin,'系统管理员')
  assert.equal(await admin.locator('.sidebar nav button').count(),8)
  await button(admin,'账号与权限').click()
  await admin.getByPlaceholder('搜索用户名或学号').waitFor()
  await admin.setViewportSize({width:375,height:812})
  for(const [name,path] of [['管理人员','staff'],['角色权限','roles'],['学生管理','students']]) {
    await link(admin,name).click()
    await admin.waitForURL(home+'admin/'+path)
    await admin.locator('.admin-list').waitFor()
    assert.equal(await link(admin,name).getAttribute('aria-current'),'page')
    assert.equal(await button(admin,'账号与权限').getAttribute('aria-pressed'),'true')
    await fits(admin)
  }
  await button(admin,'财务流水').click()
  await link(admin,'退款记录').click()
  await admin.waitForURL(home+'admin/refunds')
  await admin.reload()
  await link(admin,'支付记录').waitFor()
  assert.equal(await link(admin,'退款记录').getAttribute('aria-current'),'page')
  assert.equal(await button(admin,'财务流水').getAttribute('aria-pressed'),'true')
  await fits(admin)
  console.log('PASS 后台八个入口、账号切换、财务切换与刷新')

  const manager=await open(390)
  await login(manager,'场馆管理员')
  for(const name of ['财务流水','账号与权限','公告管理','活动审核']) assert.equal(await button(manager,name).count(),0)
  for(const path of ['payments','refunds','students','staff','roles']) {
    await manager.goto(home+'admin/'+path)
    await manager.waitForURL(home+'admin/dashboard')
    await manager.locator('.report-form').waitFor()
  }
  await button(manager,'预约订单').click()
  await manager.locator('.ledger').waitFor()
  assert.equal(await link(manager,'支付记录').count(),0)
  await fits(manager)
  assert.deepEqual(errors,[])
  console.log('PASS 默认场馆管理员可查订单，不能通过菜单或旧地址进入财务及账号页面')
} finally { await browser.close() }

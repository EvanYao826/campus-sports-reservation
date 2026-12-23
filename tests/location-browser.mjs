// 在 sports-review 数据库生成一笔可签到样例。在备份前运行，使用 Chromium 的模拟坐标。
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { createRequire } from 'node:module'
import { login } from './client.mjs'
import { isolated } from './isolated.mjs'

const project=isolated(8191,'sports-review')
const admin=await login('admin')
const {latitude,longitude}=await admin('admin/venues/2/checkin-area')
const no=randomUUID().replaceAll('-','')
execFileSync('docker',['compose','-p',project,'exec','-T','db','sh','-c',
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u sports sports'],{input:`
  INSERT INTO reservation(reservation_no,user_id,venue_id,venue_name_snapshot,start_time,end_time,
                          amount,price_snapshot,status,checkin_revision)
  SELECT '${no}',u.id,v.id,v.venue_name,NOW()+INTERVAL 5 MINUTE,NOW()+INTERVAL 65 MINUTE,
         0,JSON_ARRAY(),'CONFIRMED',NULLIF(v.checkin_revision,0)
  FROM sys_user u CROSS JOIN venue v WHERE u.username='student' AND v.id=2;`})

const {chromium}=createRequire(import.meta.url)('playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH})
try {
  const context=await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,
    permissions:[],geolocation:{latitude,longitude,accuracy:10}})
  const page=await context.newPage()
  page.setDefaultTimeout(15000)
  let attempts=0
  page.on('request',r=>{if(r.url().endsWith('/'+no+'/checkin')) attempts++})
  await page.goto(process.env.SPORTS_URL+'/#/orders')
  await page.getByRole('button',{name:'学生',exact:true}).click()
  await page.locator('.auth-form form button').click()
  const row=page.locator('#order-'+no)
  await row.getByText('立即签到',{exact:true}).tap()
  await page.getByText(/请在浏览器中允许位置权限后重试/).first().waitFor()
  assert.equal(attempts,0)
  await context.grantPermissions(['geolocation'],{origin:process.env.SPORTS_URL})
  await row.getByText('重试签到',{exact:true}).tap()
  await row.getByText('已签到',{exact:true}).first().waitFor()
  assert.equal(attempts,1)
  assert.equal((await admin('admin/orders/'+no)).order.checkinMethod,'LOCATION')
  console.log('PASS 390 像素触摸视口拒绝定位无提交，授权重试仅签到一次')
} finally { await browser.close() }

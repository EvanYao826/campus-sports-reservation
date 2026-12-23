// 只中断从备份恢复的临时库。即使断言失败也尝试恢复数据库。
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { createRequire } from 'node:module'
import { setTimeout as delay } from 'node:timers/promises'

const compose=(...args)=>execFileSync('docker',['compose','-p','sports-restore',...args],{encoding:'utf8'})
assert.equal(compose('port','app','8080').trim(),'127.0.0.1:8193')
const home='http://127.0.0.1:8193/'
const {chromium}=createRequire(import.meta.url)('playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH})
try {
  const page=await browser.newPage()
  page.setDefaultTimeout(55000)
  const venues=page.locator('.venues article')
  await page.goto(home)
  await venues.first().waitFor()
  const before=await venues.count()
  const response=()=>page.waitForResponse(r=>r.url().includes('/api/venues?'))
  const retry=page.getByRole('button',{name:'重试',exact:true}).first()
  try {
    compose('stop','db')
    const request=response()
    await page.reload({waitUntil:'domcontentloaded'})
    const failure=await request
    assert.ok(failure.status()>=500)
    await page.getByText('场地加载失败',{exact:false}).first().waitFor()
    await retry.waitFor()
    const text=await failure.text()+' '+await page.locator('body').innerText()
    assert.ok(!/jdbc:|SQLSyntax|password|DB_PASSWORD|com\.mysql|org\.springframework/i.test(text))
    console.log('PASS 数据库离线，场地查询返回',failure.status(),'，页面可重试，未发现连接信息')
  } finally {
    compose('start','db')
  }
  for(let i=0;i<45;i++) {
    const result=await fetch(home+'api/venues',{signal:AbortSignal.timeout(4000)}).catch(()=>null)
    if(result?.ok) break
    await delay(1000)
  }
  const request=response()
  await retry.click()
  assert.equal((await request).status(),200)
  await venues.first().waitFor()
  assert.equal(await venues.count(),before)
  console.log('PASS 原页面重试后恢复场地列表，共',before,'个场地')
} finally { await browser.close() }

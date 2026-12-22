// 仅限新建的 sports-review 项目。顺序执行，先验证原始四块场地，最后才新增场地和构造签到样例。
import {isolated} from './isolated.mjs'
import {execFileSync} from 'node:child_process'
import assert from 'node:assert/strict'
process.env.SPORTS_URL='http://127.0.0.1:8191'
isolated(8191,'sports-review')
const http=await fetch(process.env.SPORTS_URL+'/api/auth/session')
const session=await http.json()
assert.ok(session.demoPayment && session.demoCodes && session.demoCheckin,'仅允许在演示环境执行')
for(const suite of ['sessions','signup','demo','expiry','activities','admin','dashboard','announcements','maintenance','orders','venues','attendance','relocation','payment-deadline']) {
  console.log(suite)
  execFileSync(process.execPath,['tests/'+suite+'.mjs'],{stdio:'inherit'})
}

import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'

// 原专用实例仍使用原端口。统一回归只允许使用独立项目并核对实际发布的端口。
export function isolated(port, project) {
  if (process.env.SPORTS_URL==='http://127.0.0.1:8191') {
    const binding=execFileSync('docker',['compose','-p','sports-review','port','app','8080'],{encoding:'utf8'})
    assert.equal(binding.trim(),'127.0.0.1:8191')
    return 'sports-review'
  }
  assert.equal(process.env.SPORTS_URL,'http://127.0.0.1:'+port)
  return project
}

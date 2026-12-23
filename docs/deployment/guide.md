# V18 本地部署与恢复复演

适用于毕业设计演示版。普通启动见[项目说明](../../README.md#start)。以下流程从仓库根目录执行，适合新工作副本。运行前核对项目名、端口、数据卷和磁盘空间。旧测试卷需要保留时请换独立的 Docker 环境。不要把写入型用例或恢复命令指向演示库。

| 项目 | 服务入口 | 用途 |
| --- | --- | --- |
| campus-sports | 127.0.0.1:8180 | 日常演示，本轮无写入 |
| sports-review | 127.0.0.1:8191 | 全量回归，备份源库 |
| sports-proof | 仅容器网络 | 两项真实事务测试，第二份空库迁移结果 |
| sports-restore | 127.0.0.1:8193 | 新库还原与数据库断开测试 |

## 1. 安装与启动

需要 Node.js 22.12 以上、pnpm 11、支持 `!override` 的 Docker Compose 和可下载依赖的网络。使用 [Compose 配置](../../compose.yaml)中的 JDK 17、MySQL 8.4 与 Redis 8。应用与数据库按 Asia/Shanghai 运行。示例配置使用模拟验证码、支付与定位，端口仅绑定本机。请勿将本地演示配置直接对外发布。

```bash
set -e
docker compose ls -a
docker volume ls
mkdir -p .local/review-ui
pnpm --dir campus-sports-frontend install --frozen-lockfile
pnpm --dir campus-sports-frontend typecheck
pnpm --dir campus-sports-frontend exec vite build --outDir ../.local/review-ui

review() { docker compose -p sports-review -f compose.yaml -f tests/compose.review.yaml "$@"; }
proof() { docker compose -p sports-proof -f compose.yaml -f tests/compose.review.yaml "$@"; }
restore_lab() { docker compose -p sports-restore -f compose.yaml -f tests/compose.restore.yaml "$@"; }
wait_venues() {
  curl --silent --fail --retry 90 --retry-delay 2 --retry-all-errors --max-time 5 --output /dev/null "http://127.0.0.1:$1/api/venues"
}
review up -d --wait db redis
review run --rm --no-deps app mvn -B -ntp test
review up -d app
wait_venues 8191
```

先构建前端再启动容器，避免 Docker 创建归 root 所有的空输出目录。若下载中断，先查看 `review logs --tail 60 app`。网络恢复后可用 `review run --rm --no-deps app mvn -U -B -ntp test` 重试并重新启动应用。首次获取依赖较慢时检查日志后再次等待就绪。

2026-12-23 复演使用 Node 24.18.0、pnpm 11.15.0，已有 Docker 镜像，使用新建的空 pnpm 存储、缓存和 Maven 仓库。前端从锁文件下载 88 个包。Docker 创建的输出目录不可写，改为先创建用户可写目录，再通过 Compose 覆盖挂载到 `/ui`。Spring Boot 插件下载曾中断一次，重新启动后成功。本机还为三个项目分配了互不重叠的独立子网。复现冷安装时使用干净的工作副本，pnpm 安装时指定新的 `--store-dir` 和 `--cache-dir`，并将新的空目录挂载到应用容器的 `/root/.m2`。保留原有缓存。

## 2. 事务边界和浏览器验收

```bash
proof up -d --wait db redis
proof run --rm --no-deps -e SPORTS_BOUNDARY_TEST=sports-proof app mvn -B -ntp test -Dtest=DeliveryBoundaryIT
node tests/delivery.mjs schema
export SPORTS_URL=http://127.0.0.1:8191
node tests/review.mjs
node tests/booking-browser.mjs
node tests/p0-browser.mjs
node tests/navigation-browser.mjs
```

边界测试通过 Compose 的 `sports-proof-db-1` 主机名连接独立库，自动调度由测试替代，手动触发真实清扫逻辑。它会提交订单，只在新库运行一次。结构比对忽略数据造成的自增计数差异。浏览器脚本需要 Playwright Core 与 Chromium。本轮使用 playwright-core 1.66.0，通过 `NODE_PATH` 指向包含该包的 node_modules，`CHROMIUM_PATH` 指向匹配的 Chromium 可执行文件。保留测试产生的退款与通知，供还原后复查。

## 3. 备份、导入与断库演练

先停止其他测试和人工写入。目标库只启动 MySQL 与 Redis，保持无表，避免应用先运行 Flyway。以下脚本限定项目名，并拒绝向已有表的库导入。

```bash
restore_lab up -d --wait db redis
node tests/delivery.mjs restore
restore_lab up -d app
wait_venues 8193
node tests/delivery.mjs verify
node tests/recovery-browser.mjs
node tests/delivery.mjs verify
node tests/location-browser.mjs
```

- [备份脚本](../../tests/delivery.mjs)使用 MySQL 单事务逻辑导出，保留二进制图片，禁用删除表语句。备份写入 `.local/backups/delivery-*/sports.sql`，文件权限为 0600。导入后核对 V18、建表定义及按主键排序的全表数据。两库若有后台任务写入，先核查差异，再从静止样本重新复演。
- 启动副本后，在两端分别登录学生账号，比对同一笔已退款预约及关联消息，核对预约、收款、退款和消息汇总。Redis 的登录会话和验证码不属于 MySQL 备份。
- [断库脚本](../../tests/recovery-browser.mjs)只停启 sports-restore 的数据库。若进程异常中止，先执行 `restore_lab start db`，等待接口恢复，再核对交易。最后的[定位测试](../../tests/location-browser.mjs)只给 8191 新增一笔样例，应放在两库核对完成后。
- 演练结束可执行 `review down`、`proof down`、`restore_lab down`。默认保留命名卷。演示数据、备份和凭据均不进入 Git。真实升级前需单独备份目标环境，并在副本验证应用版本和迁移兼容性，避免用旧数据覆盖升级后的交易。

实际结果见[开发回归报告](../testing/report.md)。

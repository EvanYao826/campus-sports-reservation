# 跃动校园 · 校园体育场地预约管理系统

Spring Boot 3 + MyBatis-Plus + MySQL 8.4 + Vue 3 + TypeScript。当前为本地演示版，支持学生注册登录、选场、免费预约、收费模拟支付、订单取消及后台查看。

[首轮验收与启动](docs/首轮验收.md) · [V1.1 规划书](docs/项目规划书.md) · [开发路线图](docs/V1.1/P-实施计划.md)

使用 Node 22.12+、pnpm 11、Docker Compose，在仓库根目录执行以下命令。

```bash
pnpm --dir campus-sports-frontend install --frozen-lockfile
pnpm --dir campus-sports-frontend build
docker compose up -d
docker compose logs -f app
```

出现 `Started SportsApplication` 后打开 [本机验收页面](http://localhost:8180/)，登录弹窗提供三种角色的演示账号。仅限本地数据，不要将本配置用于公网部署。

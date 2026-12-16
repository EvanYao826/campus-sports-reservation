# 跃动校园 · 校园体育场地预约管理系统

Spring Boot 3 + MyBatis-Plus + MySQL 8.4 + Vue 3 + TypeScript。当前为本地演示版，支持学生注册登录、场地预约、模拟支付、订单取消、活动申报与报名、后台管理与活动审核。

[验证码注册与资料保护](docs/验证码注册与资料保护.md) · [活动中心与验收步骤](docs/活动中心与模块借鉴.md) · [首轮验收与启动](docs/首轮验收.md) · [V1.1 规划书](docs/项目规划书.md) · [开发路线图](docs/V1.1/P-实施计划.md)

使用 Node 22.12+、pnpm 11、Docker Compose，在仓库根目录执行以下命令。

```bash
pnpm --dir campus-sports-frontend install --frozen-lockfile
pnpm --dir campus-sports-frontend build
docker compose up -d
docker compose logs -f app
```

出现 `Started SportsApplication` 后打开[本机验收页面](http://localhost:8180/)，访客可以查看场地时段和[活动中心](http://localhost:8180/#/activities)。点击「立即预约」「我的预约」或右上角「登录」打开登录弹窗，内含三种角色的演示账号。仅限本地数据，不要将本配置用于公网部署。

本地默认使用模拟验证码。点「注册」并选择手机号或邮箱，完成验证码验证后一次性填写学生资料。真实发送需单独配置 SMTP 和短信网关。

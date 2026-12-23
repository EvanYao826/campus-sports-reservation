<div align="center">

<img src="campus-sports-frontend/public/mark.svg" width="64" alt="跃动校园标志">

# 跃动校园 · 校园体育场地预约管理系统

**查空闲时段、约运动场地、发起校园活动。学生和场馆老师在同一个 Web 应用里协作。**

![Java 17](https://img.shields.io/badge/Java-17-E76F00?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![Vue 3](https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&logoColor=white)
![TypeScript 5](https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript&logoColor=white)
![MySQL 8.4](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)
![Redis 8](https://img.shields.io/badge/Redis-8-DC382D?logo=redis&logoColor=white)
[![MIT License](https://img.shields.io/badge/License-MIT-076D0B)](LICENSE)

[应用展示](#preview) · [快速启动](#start) · [演示账号](#demo) · [系统架构](#architecture) · [业务设计](#design) · [回归测试](#tests) · [项目文档](#docs)

</div>

## 📖 项目简介

跃动校园是一个软件工程毕业设计项目，采用 Spring Boot + Vue 前后端分离架构，支持桌面和手机浏览器。访客可以查场地、看价格、选时段和浏览已发布活动。选好时段后点击「登录后预约」。系统复查余位后，由学生确认提交。报名和个人记录也需要登录。

- **场地预约**支持篮球、羽毛球、网球和乒乓球。免费场地提交即确认，收费场地先保留时段，支付成功后确认。
- **活动中心**支持学生申报、管理员审核、驳回修改、限额报名、重叠提醒和取消报名。管理员可调整或取消未开始的活动，站内消息通知报名者。首页展示最近三项尚未开始的活动。
- **场地管理**支持分类与[本地配图裁剪](docs/场地与规则管理.md#photo)、每周开放时段、特殊日期、分时价格试算和每块场地的预约限制。场馆管理员可分别获授权调整日历与价格。
- **[管理工作台](http://localhost:8180/#/admin/dashboard)** 支持今日、近 7 天和近 30 天的预约趋势对比、时段热力图、运动类型分布、场地排行和授权范围内的模拟收退款汇总。
- **[履约与评价](docs/履约与评价.md)** 支持[学生定位签到、人工补签](docs/到场签到流程.md)、自动完成、漏签核实与更正。学生可提交场馆反馈或匿名公开评价。
- **[场地维护与通知](docs/场地维护与通知.md)** 支持检修计划、临时关闭、影响预览、批量取消、自动全退和学生站内消息。
- **[订单与财务管理](docs/订单与财务管理.md)** 支持多条件分页查单、支付与退款流水、人工取消、原号重试和操作记录。
- **管理后台**按角色和负责场地限制数据范围。系统管理员可管理账号、授权场地、配置场馆管理员权限及审核活动。场馆管理员按授权处理负责场地的签到与漏签。演示库首次使用请在场地管理中批量校准示例坐标。

> [!NOTE]
学生可从右上角账号菜单修改密码，所有设备需重新登录。V18 为场地资料和个人消息增加版本检查。升级前请备份数据库，同时更新前后端并刷新已打开的页面，参见[第二轮修复与回归](docs/2026-12-22-第二轮修复验证.md)。

> 当前为本地演示版。场地和活动均为示例数据，支付与退款不涉及真实资金。验证码默认在注册弹窗内模拟展示，真实投递需另行配置。

<a id="preview"></a>
## 📸 应用展示

**场地预约** · 按日期、时长、运动类型、价格或位置筛选，支持只看有可约时段的场地，点击「查看时段」即可查询空闲时间。

[![场地预约首页，展示四类场地、开放时间、位置与价格](docs/screenshots/venues.jpg)](docs/screenshots/venues.jpg)

| 活动中心 | 管理后台 |
| :---: | :---: |
| [![活动广场，展示举办单位、负责人、时间地点与报名人数](docs/screenshots/activities.jpg)](docs/screenshots/activities.jpg) | [![系统管理员查看场地开放状态、开放时间和收费标准](docs/screenshots/admin.jpg)](docs/screenshots/admin.jpg) |

| 手机端 · 选择场地 | 手机端 · 选择时段 | 手机端 · 模拟支付 | 手机端 · 活动报名 |
| :---: | :---: | :---: | :---: |
| [![手机端场地列表](docs/screenshots/mobile.jpg)](docs/screenshots/mobile.jpg) | [![选择羽毛球场和 1.5 小时的预约时段](docs/screenshots/booking.jpg)](docs/screenshots/booking.jpg) | [![模拟支付弹窗，展示金额、付款倒计时和成功失败选项](docs/screenshots/payment.jpg)](docs/screenshots/payment.jpg) | [![篮球交流赛详情、报名人数和报名入口](docs/screenshots/event.jpg)](docs/screenshots/event.jpg) |

上图为早期演示截图，手机端使用 Chromium 触摸视口。新版后台可查看[账号与权限](docs/screenshots/admin-roles.png)和[财务流水](docs/screenshots/admin-refund.png)。点击图片可查看原图。[场地示意图来源](docs/场地示意图.md)

<a id="start"></a>
## 🚀 快速启动

准备 Node.js 22.12+、pnpm 11 和带 Compose 的 Docker。后端使用仓库中的 [pom.xml](campus-sports-backend/pom.xml)，容器内已包含 Maven 和 JDK 17。

```bash
git clone https://github.com/EvanYao826/campus-sports-reservation.git
cd campus-sports-reservation

pnpm --dir campus-sports-frontend install --frozen-lockfile
pnpm --dir campus-sports-frontend build
docker compose up -d
docker compose logs -f app
```

看到 `Started SportsApplication` 后按 `Ctrl+C` 退出日志，打开 **[http://localhost:8180/](http://localhost:8180/)**。首次运行会下载镜像和 Maven 依赖。Flyway 自动建表并写入演示场地，应用在空用户表中创建演示账号。

<details>
<summary>本地开发、端口设置与重启</summary>

| 目的 | 在仓库根目录执行 |
| --- | --- |
| 查看应用、MySQL 和 Redis 的状态 | `docker compose ps` |
| 启动支持热更新的前端 | `pnpm --dir campus-sports-frontend dev` |
| 更新 8180 上的前端页面 | `pnpm --dir campus-sports-frontend build` |
| 修改 Java 代码后重启应用 | `docker compose restart app` |
| 停止服务并保留 MySQL 数据卷 | `docker compose stop` |

前端开发服务器默认把 `/api` 代理到 `127.0.0.1:8180`。如端口被占用，可在根目录的 `.env` 中设置 `SPORTS_PORT=8188`，重新执行 `docker compose up -d`，再访问 `http://localhost:8188/`。使用热更新时也要同步修改 [Vite 代理地址](campus-sports-frontend/vite.config.ts)。

第一次升级到 Redis 版时，请用 `docker compose up -d` 创建新服务并重新登录。仅重启应用会保留有效会话。演示环境关闭了 Redis 持久化，重启 Redis 会清空会话、验证码和限流记录。

</details>

<a id="demo"></a>
## 🎮 演示账号与体验路径

学生点击右上角「登录」，也可以选择「注册」，用手机号或邮箱验证后填写学生资料。管理人员请直接打开[后台登录页](http://localhost:8180/#/admin/login)。两端均可点击对应的体验账号自动填入。

在同一个浏览器窗口中，可以同时登录一个学生账号和一个管理账号。刷新、退出和登录超时分别生效。同一端的多个标签页仍共用一个账号。首次升级到双端会话后，请刷新原有页面并分别登录。

| 身份 | 账号 | 密码 | 推荐体验 |
| --- | --- | --- | --- |
| 学生 | `student` | `Sport123` | [场地预约](http://localhost:8180/) · [我的预约](http://localhost:8180/#/orders) · [活动中心](http://localhost:8180/#/activities) |
| 系统管理员 | `admin` | `Sport123` | [工作台](http://localhost:8180/#/admin/dashboard) · [账号与授权](docs/第一批后台验收.md) · [活动审核](http://localhost:8180/#/admin/activities) |
| 场馆管理老师 | `manager` | `Sport123` | [查看东区羽毛球场及订单](http://localhost:8180/#/admin/venues)，默认隐藏支付金额 |

### 体验一次收费预约

1. 以学生身份选择「综合馆羽毛球场」，选明天的空闲时段，时长选 1.5 小时。按演示单价 15 元/小时，本次应付 **22.50 元**。
2. 提交后进入「我的预约」，点击「去支付」。先模拟失败，再模拟成功，观察预约从「待支付」变为「已预约」。
3. 在开场至少 2 小时前取消，核对「已全额退款」和原始金额。切回场地页，可重新选择刚才的时段。

### 体验一次活动审核

在[学生端](http://localhost:8180/)登录学生账号，在新标签页打开[后台登录页](http://localhost:8180/#/admin/login)，登录系统管理员账号。

1. 学生打开[申报活动](http://localhost:8180/#/activities/new)，填写举办单位、地点、未来时间和人数上限，在「我的申报」查看进度。
2. 管理员刷新「活动审核」，可填写原因驳回。学生可带回原资料修改后重新提交，旧审核记录保留。
3. 管理员选择「通过并发布」。学生刷新活动广场，即可查看详情、报名或在活动开始前取消报名。

**活动发布与场地预约分别办理。** 活动地点为文本，审核通过不会占用场地或产生费用。举办方仍需提前落实场地。

<a id="architecture"></a>
## 🏗️ 系统架构

```mermaid
flowchart TB
    Browser["桌面与手机浏览器"] --> Web["Vue 3 · 学生端与管理后台"]
    Web -->|HTTP /api| Security["Spring Security · 会话、CSRF 与角色校验"]
    Security --> Accounts["注册与个人资料"]
    Security --> Venues["场地与时段"]
    Security --> Orders["预约、模拟支付与退款"]
    Security --> Events["活动申报、审核与报名"]
    Accounts --> DB[("MySQL 8.4")]
    Venues --> DB
    Orders --> DB
    Events --> DB
    Accounts -->|验证码与限流| Redis[("Redis 8")]
    Security -->|Spring Session| Redis
    Accounts -.->|可选| Delivery["邮件与短信网关"]
    classDef surface fill:#e6ffe4,stroke:#076d0b,color:#003405
    classDef core fill:#0b5c10,stroke:#076d0b,color:#f6fff6
    class Browser,Web,Accounts,Venues,Orders,Events,Delivery surface
    class Security,DB,Redis core
```

| 层次 | 技术选型 | 主要职责 |
| --- | --- | --- |
| 前端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、ECharts | 管理工作台图表、两端导航、登录弹窗、时段选择、订单与审核界面 |
| 后端 | Java 17、Spring Boot 3、Spring Security、Maven | 身份认证、权限校验、事务和超时任务 |
| 业务数据 | MySQL 8.4、MyBatis-Plus、Flyway | 数据迁移、行锁、价格快照和订单记录 |
| 会话与验证码 | Redis 8、Spring Data Redis、Lettuce、Spring Session、Lua | 跨实例共享会话、验证码单次消费、发送限流 |
| 本地运行 | Docker Compose | 编排应用、MySQL 和 Redis，默认仅将 Web 服务绑定到本机 |

<a id="design"></a>
## ✨ 核心业务设计

### 1. 同一时段只能预约一次

按默认配置，学生可选今天至第 7 天的场地，每半小时一个起点，单次可选 60、90 或 120 分钟。同一学生不能在相同时段预约不同场地，同场地相邻预约的连续时长上限为 2 小时。

提交时，后端在事务内**先锁学生记录，再锁场地记录**，重新校验开放时间、维护、报价和冲突。例如，已有 14:00–15:00 的有效预约时，14:30–15:30 会被拦截，15:00 开始的预约仍可按其他规则校验。

[时段计算与冲突判断](campus-sports-backend/src/main/java/com/campus/sports/service/SlotCalculator.java) · [预约事务](campus-sports-backend/src/main/java/com/campus/sports/service/ReservationService.java)

### 2. 预约、支付和退款分别记账

```mermaid
flowchart LR
    Submit["提交预约"] -->|免费| Confirmed["已预约"]
    Submit -->|收费| Pending["待支付"]
    Pending -->|支付成功| Confirmed
    Pending -->|支付失败，换单重试| Pending
    Pending -->|到期| Expired["已超时"]
    Pending -->|主动取消| Cancelled["已取消"]
    Confirmed -->|默认至少提前 2 小时| Cancelled
    Cancelled -->|已付款且全退| Refund["登记退款后模拟到账"]
    Confirmed -->|学生定位或管理员补签| Signed["已签到"]
    Signed -->|场次结束| Finished["已完成"]
    Confirmed -->|结束未签到| Verify["漏签待核实"]
    Verify -->|已到场| Finished
    Verify -->|未到场| Absent["已爽约"]
    Finished --> Review["学生评价"]
    classDef done fill:#e6ffe4,stroke:#076d0b,color:#003405
    classDef closed fill:#eef1f0,stroke:#677d70,color:#243a2a
    class Confirmed,Refund done
    class Expired,Cancelled closed
    style Pending fill:#fff2d9,stroke:#ab6a00,color:#734400
    style Submit fill:#0b5c10,stroke:#076d0b,color:#f6fff6
```

- `reservation` 保存预约时段、场地名称和价格快照。免费预约无需支付单。
- `payment_order` 记录每次支付尝试。失败后新建支付单，原截止时间不变。重复提交同一支付结果直接返回已有状态。
- `refund_order` 保留退款金额、原因和处理状态。学生合规取消已付单时全退，管理员可在开场前选择全退或不退并记录原因。失败后沿用原退款号重试。

默认付款截止时间取**提交后 10 分钟**和**开场时间**中的较早者。超时任务每轮结束 5 秒后再次扫描，查询空闲时段时也会排除已到期的占位。

付款与下单都按学生、场地的顺序加锁，直到事务提交才释放。付款拿到预约和支付单锁后重新检查截止时间，等待期间已超时的订单会关单。已在截止前确认但尚未提交的付款，会让同场重订和本人跨场重订等待提交后再判断占用。

[数据库迁移](campus-sports-backend/src/main/resources/db/migration) · [模拟支付入口](campus-sports-backend/src/main/java/com/campus/sports/controller/MockPaymentController.java)

### 3. 活动审核与限额报名

只有待审核的申报可以被处理，驳回须填写原因。报名和取消都先锁定对应的活动记录，再检查开始时间和名额。活动与学生的联合主键防止重复报名，取消后名额立即释放。

[活动服务](campus-sports-backend/src/main/java/com/campus/sports/service/ActivityService.java) · [审核界面](campus-sports-frontend/src/ActivityReview.vue)

### 4. 账号验证与姓名保护

新用户验证通过后一次性提交用户名、真实姓名、学号、学院和年级。保存后五项资料锁定。公开活动的负责人和学生自己的订单显示用户名。真实姓名仅在活动审核和授权范围内的预约管理中展示。

注册验证码有效期 5 分钟，同一联系方式发送间隔 60 秒，连续输错 5 次后失效。同一来源 IP 在 10 分钟内最多发送 30 次。Redis Lua 脚本将校验、错误计数和成功删除放在一次操作中。

[账号与资料](campus-sports-backend/src/main/java/com/campus/sports/service/RegistrationService.java) · [权限配置](campus-sports-backend/src/main/java/com/campus/sports/config/SecurityConfig.java) · [验证码脚本](campus-sports-backend/src/main/resources/redis)

<a id="tests"></a>
## 🧪 回归测试

在项目根目录执行 `docker compose run --rm --no-deps app mvn -B -ntp test` 可运行[时段单元测试](campus-sports-backend/src/test/java/com/campus/sports/service/SlotCalculatorTest.java)，覆盖分段计价、缺失或重叠的价格规则、维护边界和连续预约上限。

下列接口测试会创建学生、订单和活动。建议使用独立 Compose 项目，保留 8180 的演示数据。以下命令适用于 Bash，前端需已构建。

```bash
SPORTS_PORT=8181 docker compose -p sports-check up -d
docker compose -p sports-check logs -f app
# 出现 Started SportsApplication 后按 Ctrl+C 退出日志

SPORTS_URL=http://127.0.0.1:8181 node tests/sessions.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/signup.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/demo.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/expiry.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/activities.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/admin.mjs
SPORTS_URL=http://127.0.0.1:8181 node tests/dashboard.mjs
node tests/redis-lua.mjs

docker compose -p sports-check stop
```

| 测试入口 | 主要场景 |
| --- | --- |
| [sessions.mjs](tests/sessions.mjs) | 同站双端登录、入口角色校验、Cookie 轮换、CSRF 隔离与独立退出 |
| [signup.mjs](tests/signup.mjs) | 手机号和邮箱注册、验证码失效、资料续填与重复提交 |
| [demo.mjs](tests/demo.mjs) | 同场竞争、跨场冲突、支付重试、重复支付、取消和退款 |
| [admin.mjs](tests/admin.mjs) | 工作台范围、账号启停、权限撤销、场地隔离及会话失效，临时调整并还原场馆管理员权限 |
| [attendance.mjs](tests/attendance.mjs) | 在 sports-attendance 独立库验证签到授权、自动完成、爽约核实与评价，详见[验收步骤](docs/履约与评价.md) |
| [maintenance.mjs](tests/maintenance.mjs) | 在 sports-check 中单独验证三类订单清退、通知失败回滚、并发付款及权限，详见[验收步骤](docs/场地维护与通知.md) |
| [orders.mjs](tests/orders.mjs) | 另用 [sports-orders 隔离库](docs/订单与财务管理.md#隔离验证) 验证人工取消、并发退款、权限与对账 |
| [dashboard.mjs](tests/dashboard.mjs) | 在 sports-check 隔离库临时写入跨日订单，对比预约量、收退款和管理范围，完成后清理测试流水 |
| [expiry.mjs](tests/expiry.mjs) | 在 sports-check 内缩短测试订单期限，验证自动关单、时段释放与迟到支付 |
| [导航与预约回归](tests/navigation-browser.mjs) | 在独立 sports-review 环境核对访客选时段、登录复查、模拟支付和退款、后台分组及权限，见[测试报告](docs/testing/report.md) |
| [payment-deadline.mjs](tests/payment-deadline.mjs) | 在独立 sports-review 库阻塞支付单或事件写入，验证跨截止点重订和支付结果 |
| [activities.mjs](tests/activities.mjs) | 访客权限、审核、抢最后一个名额及取消报名 |
| [redis-lua.mjs](tests/redis-lua.mjs) | 过期时间、投递失败清理、IP 滑动窗口 |
| [redis.mjs](tests/redis.mjs) | 需额外启动第二个实例，按[双实例验证步骤](docs/验证码注册与资料保护.md#redis-配置与验证)检查会话共享和并发消费 |

<a id="structure"></a>
## 📁 项目结构

```text
campus-sports-reservation/
├── campus-sports-backend/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/campus/sports/
│       │   ├── common/                # 共享业务状态
│       │   ├── config/                # 安全配置与演示数据初始化
│       │   ├── controller/            # HTTP 接口
│       │   ├── dto/                   # 请求参数
│       │   ├── entity/                # 数据库实体
│       │   ├── exception/             # 统一异常处理
│       │   ├── mapper/                # MyBatis-Plus 数据访问接口
│       │   ├── security/              # 会话过滤器
│       │   ├── service/               # 业务规则、事务与超时处理
│       │   ├── utils/                 # 校园时间、订单编号
│       │   ├── vo/                    # 返回给前端的数据
│       │   └── SportsApplication.java
│       └── resources/                 # 配置、Mapper XML、Flyway 迁移、Redis Lua 脚本
├── campus-sports-frontend/
│   ├── public/                        # 标志与场地示意图
│   └── src/                           # Vue 页面、组件、路由、接口和样式
├── docs/                              # 规划、方案、验收记录和截图
├── tests/                             # 接口与 Redis 回归脚本
└── compose.yaml                       # 本地服务编排
```

后端按技术层组织，类名标明业务。以提交预约为例，[ReservationController](campus-sports-backend/src/main/java/com/campus/sports/controller/ReservationController.java) 接收请求，[ReservationService](campus-sports-backend/src/main/java/com/campus/sports/service/ReservationService.java) 在事务内锁定学生和场地、复核时段及价格，再调用 [ReservationMapper](campus-sports-backend/src/main/java/com/campus/sports/mapper/ReservationMapper.java) 写入订单。跨表查询的 SQL 放在 [resources/mapper](campus-sports-backend/src/main/resources/mapper)。

<a id="docs"></a>
## 📚 项目文档与开发计划

| 想了解的内容 | 入口 |
| --- | --- |
| 交付复演与答辩 | [部署及恢复](docs/deployment/guide.md) · [答辩 PDF](docs/delivery/答辩演示稿.pdf) · [演示脚本](docs/delivery/demo.md) · [论文素材](docs/thesis/README.md) |
| 三类角色、页面精简和待交付项 | [功能与交付清单](docs/delivery/checklist.md) · [E01–E19 测试报告](docs/testing/report.md) |
| 业务与代码审查、修复建议及验收标准 | [2026-12-20 全项目审查报告](docs/2026-12-20-全项目审查报告.md) |
| 到场签到、爽约核实与学生评分 | [履约与评价](docs/履约与评价.md) |
| 预约订单、支付流水、人工取消与退款重试 | [订单与财务管理](docs/订单与财务管理.md) |
| 场地分类、配图、开放日历、分时价格与预约限制 | [场地与规则管理](docs/场地与规则管理.md) |
| 项目背景、角色和交付目标 | [项目规划书](docs/项目规划书.md) · [V1.1 需求基线](docs/V1.1/R-需求文档.md) |
| 数据模型与开发阶段 | [数据库设计](docs/V1.1/01-数据库设计/D-设计方案.md) · [13 阶段路线图](docs/V1.1/P-实施计划.md) |
| 预约、支付和活动验收 | [首轮验收](docs/首轮验收.md) · [活动中心与模块借鉴](docs/活动中心与模块借鉴.md) |
| 真实验证码发送与 Redis 部署 | [验证码注册与资料保护](docs/验证码注册与资料保护.md) |
| 全部文档 | [文档导航](docs/README.md) |

公告支持定时发布、置顶与撤下。工作台可按场地和日期查看预约与收退款明细。后台「财务流水」包含支付和退款记录，「账号与权限」包含学生、管理人员和角色权限。当前尚未接入学校学籍系统和真实支付渠道。

> [!WARNING]
> 请勿将演示配置直接用于公网。真实部署前需关闭 `demo` 配置，使用独立数据库并更换默认凭据和 `OTP_HMAC_KEY`。联系方式验证只能确认收件能力，无法证明学生身份。

## 📄 许可证

本项目采用 [MIT License](LICENSE)。

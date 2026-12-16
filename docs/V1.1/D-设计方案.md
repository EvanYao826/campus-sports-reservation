# 跨阶段架构与一致性设计

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　跨阶段架构与一致性设计 · 依赖　[需求基线](R-需求文档.md)

## 阅读摘要

学生端和后台共用一个 Web 工程，调用后端按模块提供的接口。后端用数据库事务复核占用和款项，页面依照返回状态展示结果，首版不连接外部收款渠道。

## 设计对象登记表

路径相对仓库根目录，阶段文档沿用以下简写。后端按技术层分包，阶段草案中的业务路径以当前 [项目结构](../../README.md#structure) 为准。

| 对象 | 类型和规划路径或符号 | 职责 |
| --- | --- | --- |
| B | 后端根目录 `campus-sports-backend/` | Spring Boot 3、MyBatis-Plus、测试和构建入口 |
| J | Java 包 `B/src/main/java/com/campus/sports/` | common、config、controller、dto、entity、exception、mapper、security、service、utils、vo |
| DB | MySQL 8 迁移目录 `B/src/main/resources/db/migration/` | 表、索引、外键和唯一约束，表名见 01 字典 |
| F | 前端根目录 `campus-sports-frontend/` | Vue 3、TypeScript、Vite、Element Plus |
| W | 前端源码 `F/src/` | api、router、layouts、stores、components、utils、assets、views/student、views/admin |
| API | 接口说明 `docs/api/openapi.yaml` | 各阶段同步维护的请求、响应和错误样例 |
| MOCK | 内部模拟渠道 `J/controller/MockPaymentController.java` | 服务端生成与核实模拟结果，不出网 |
| Redis | Compose 服务 `redis` | Spring Data Redis 与 Lettuce 执行验证码、限流脚本，Spring Session 共享会话。预约占位和账务一致性由 MySQL 保障 |

## 跨端约定草案

- **BR-01、BR-02**。W 由路由选择学生或后台布局，权限信息控制导航。J 先取得登录主体，再校验功能和目标资源，列表与统计在查询时限定范围。请求中的用户 ID 不能替代登录主体。
- **BR-03 至 BR-10**。W 的页面通过 `W/api/` 调用 J。根包下统一划分 Controller、Service、Mapper、Entity、DTO、VO 等层，控制器接收请求，服务决定权限和事务，映射层读写 DB。订单以服务端返回值重新渲染，倒计时与试算仅作提示。
- **BR-11 至 BR-13**。学生页和管理页复用日期、金额和错误展示。手机上把宽表转换为可操作卡片，关键动作可触摸、可键盘到达。加载期间防重复提交，错误时保留筛选并允许重查。
- **建议接口约定**。阶段路径如省略前缀均以 `/api` 开始。标识符以十进制字符串传输，金额为两位小数字符串，时间按校园本地时区 `Asia/Shanghai` 传带偏移的 ISO 8601，日期用 `YYYY-MM-DD`。成功查询或操作返回 200，新建返回 201。错误提供 `code` 和可读的 `message`，格式错误 400，未登录 401，无权 403，资源不存在 404，业务冲突 409。阶段细节以各 D 为草案，开发时由后端维护 API，前端类型及 mock 使用同一份样例。
- **建议列表约定**。分页列表用 `page` 和 `size`，默认 1、20，响应含 `items` 和 `total`。订单按创建时间及 ID 倒序，时段按起点升序。未完成阶段没有历史客户端兼容负担。

## 不可破坏的关系

| 对象 | 不变量 | 保护位置 |
| --- | --- | --- |
| 时段 | 半开区间，旧开始早于新结束且旧结束晚于新开始才算重叠 | 05 展示，06 在事务内重新计算，09 维护共用场地锁 |
| 预约 | 待支付只表示占用，已预约才有使用资格 | 06–07 同一套规则，过期即使未清扫也不占位 |
| 支付 | 一笔预约可有多次尝试，至多一次有效收款，退款不重置收款资格 | 01 约束与 07 条件更新 |
| 退款 | 原支付和预约金额不变，退款记录可追溯到支付与操作原因 | 08 金额检查，09 复用 |
| 履约 | 已取消、已超时不得签到或评价 | 10 使用服务端状态校验 |

详细契约按 [阶段路线图](P-实施计划.md) 定位。跨阶段口径见 [决策记录](O-待确认问题.md)。

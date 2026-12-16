# 04 场地与规则 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　04 场地与规则 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

后台把日历和价格分别提交，服务在锁定场地后校验有效区间，生成供查询和下单共用的计价输入。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 配置模块 | `J/category/`、`J/venue/VenueController.java`、`J/schedule/ScheduleService.java`、`J/pricing/PriceService.java` | 分类、资源、时间规则及试算 | 新增 |
| 数据表 | `venue_category`、`venue`、`venue_schedule`、`venue_price_rule`、候选 `reservation_policy` | 保存独立规则 | 复用或按 01 决策增加 |
| 管理页 | `W/views/admin/venue/`、`W/views/admin/schedule/`、`W/api/venue.ts` | 列表、规则编辑和授权反馈 | 新增 |

## 处理流程与边界

- `GET /api/admin/venues` 按范围查询。`POST /api/admin/venues` 接收 categoryId、venueName、location、status、pricingType，返回 id。按 ID 编辑或停用，已引用的资源保留历史关系。分类通过 `/api/admin/categories` 维护。
- 建议按场地 ID 分设 `schedule`、`prices`、`policy` 子资源。开放区间含星期、起止、启用状态。价格另含生效日期、失效日期、单位分钟和单价。校验起止、同日重叠、规则生效期，禁止零时长和同一时刻命中多套价格。配置与提交按相同场地互斥。
- FREE 试算恒为 0.00，PAID 缺价时不可售。按各时间段匹配工作日或周末规则，服务端使用 BigDecimal，保留价格分段。预约窗口、时长、取消提前量及支付有效期由 ADMIN 调整。编辑规则时展示对将来订单的影响，历史快照不随之变动。

[决策记录](O-待确认问题.md) 涉及 Q1 开放和计价粒度、Q4 预约上限与日期窗口。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

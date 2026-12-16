# 05 场地查询 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　05 场地查询 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

场地详情页按日期请求日历，后端从开放时间扣除维护及有效占用，再合并价格和个人限制返回时段。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 查询 | `J/venue/VenueQueryController.java`、`J/schedule/AvailabilityService.java` | 列表与区间计算 | 新增 |
| 表 | `venue_category`、`venue`、`venue_schedule`、`venue_price_rule`、`venue_maintenance`、`reservation` | 只读资源和占用 | 复用 |
| 页面 | `W/views/student/venue/List.vue`、`Detail.vue`、`W/api/venue.ts` | 筛选、日期切换与时段选择 | 新增及修改 |

## 处理流程与边界

1. `GET /api/venues` 支持 categoryId、date、minPrice、maxPrice、status 筛选，采用公共分页。`GET /api/venues/{id}` 返回名称、位置、描述、分类、开放时间和价格单位。建议以选定日的最低小时折算价标注起价，最终以选中区间报价为准。
2. `GET /api/venues/{id}/availability` 要求 date，可传成对的 startTime、endTime 试算。返回可选区间、不可用原因、单位价格及选区总价，不返回占用者。服务端排除过去、关闭、维护、CONFIRMED 和仍有效的 PENDING_PAYMENT。
3. 日期切换仅接受最后一次请求的响应。无时段时保留日历供换日，失败可重查。手机使用纵向时段与固定可见的合计，禁用项显示文字原因。查询不写订单，也不承诺最终有位。

[决策记录](O-待确认问题.md) 涉及 Q1 开放和计价粒度、Q2 临近开场的支付期限、Q4 预约上限与日期窗口。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

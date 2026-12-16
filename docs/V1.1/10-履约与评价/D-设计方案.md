# 10 履约与评价 · 设计方案

> V1.1 · 决策已采纳，待独立评审 · 最后更新 2026-12-16
>
> 范围　10 履约与评价 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

签到入口写入操作记录，结束处理按签到和当前预约状态结单，学生评价接口再次检查本人和已完成条件。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 履约 | `J/reservation/CheckinService.java`、`FinishReservationTask.java` | 签到、完成和核实缺席 | 新增 |
| 评价 | `J/review/ReviewController.java` | 归属和评价校验 | 新增 |
| 表 | `reservation`、`reservation_checkin`、`reservation_review` | 记录结果、时间和操作人 | 复用 |
| 页面 | `W/views/admin/reservation/`、`W/views/student/reservation/` | 签到、待核实、评分入口 | 修改 |

## 处理流程与边界

- `PUT /api/admin/reservations/{id}/checkin` 按场地授权，锁定预约后仅受理 `CONFIRMED`。建议可签到区间为开始至结束前，记录 checkinTime、operatorId。重复签到返回原记录。签到不提前把状态改为完成。
- 结束任务只处理到期且仍确认的订单。有签到转 `COMPLETED`，无签到按 Q7 核实后转 `NO_SHOW`。待核实是列表条件。取消、签到和结单竞争时重新读取状态和签到，不能覆盖已取消单。
- 建议 `POST /api/reservations/{id}/reviews` 接收整数 rating 和文本 content，按 1–5 分、每单一评制作样例。服务端核对归属和 COMPLETED。页面提交成功后显示已评，爽约、取消、未完成不可评。

[决策记录](O-待确认问题.md) 涉及 Q6 维护覆盖在用订单、Q7 爽约判定。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

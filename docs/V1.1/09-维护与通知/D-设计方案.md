# 09 维护与通知 · 设计方案

> V1.1 · 决策已采纳，待独立评审 · 最后更新 2026-12-16
>
> 范围　09 维护与通知 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

维护服务与预约写入共用场地锁，重新查询交叉订单，调用取消及退款登记并保存个人通知，提交后处理退款结果。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 维护入口 | `J/maintenance/MaintenanceController.java`、`MaintenanceService.java` | 范围检查、冲突核对与清退 | 新增 |
| 取消及通知 | `J/refund/RefundService.java`、`J/reservation/ReservationService.java`、`J/notice/UserNoticeService.java` | 复用取消和退款，增加站内通知 | 复用与新增 |
| 表 | `venue`、`venue_maintenance`、`reservation`、`payment_order`、`refund_order`、候选 `user_notice` | 记录维护及受影响订单 | 复用或按 01 扩充 |
| 页面 | `W/views/admin/maintenance/`、`W/views/student/reservation/Notices.vue` | 影响预览与个人提示 | 新增 |

## 处理流程与边界

1. `POST /api/admin/maintenance` 传 venueId、startTime、endTime 和 reason。操作人取自会话。建议用同一入口管理临时关闭，展示计划中、进行中、已结束和撤销记录。预览影响数量，不能向无财务权限人员展示支付金额。
2. 获得场地锁后复核交叉区间，按 ID 顺序处理预约。仅处理有效占用，已到期先按超时关单。免费确认单取消，待付单取消并关闭未决支付，已付款取消并全额登记退款。维护可覆盖学生自主取消截止点。已签到或在用的冲突按 Q6。
3. 维护、预约变化、退款登记和站内通知在同一事务内完成。任一写入失败整体回滚。按维护、预约和收件人去重。提交后执行模拟退款。返回维护 ID、受影响笔数。建议 `GET /api/notices/my` 展示本人场地、时段、原因和订单入口。
4. 05 和 06 使用有效维护记录检查交叉。维护结束后恢复符合规则的空闲区间，历史取消单不自动恢复。并发支付先成功则按已付清退，维护先关闭则禁止再次付款。

[决策记录](O-待确认问题.md) 涉及 Q6 维护覆盖在用订单。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

# 06 免费预约 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　06 免费预约 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

提交服务在同一事务锁定学生与场地，按最新数据重验后写入免费预约，详情和管理页重新读取结果。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 接口与事务 | `J/reservation/ReservationController.java`、`ReservationService.java`、`ReservationMapper.java` | 提交、冲突、查单、取消 | 新增 |
| 表 | `sys_user`、`venue`、`venue_schedule`、`venue_price_rule`、`venue_maintenance`、`reservation` | 串行写入与当前状态检查 | 复用 |
| 规则 | `J/schedule/AvailabilityService.java`、`J/pricing/PriceService.java` | 复核日历和金额 | 复用 |
| 页面 | `W/views/student/reservation/`、`W/views/admin/reservation/`、`W/api/reservation.ts` | 确认、本人订单、后台列表 | 新增 |

## 处理流程与边界

### 请求和结果

`POST /api/reservations` 提交场地、起止时间及确认金额，用户取自会话。首轮使用 venueId、start、minutes、expectedAmount，服务端推导结束时间并复核确认金额。成功返回 id、reservationNo、场地名称、起止、amount、status、expireTime。免费单为 `CONFIRMED`、`0.00`、截止时间空，显示“无需支付”。收费分支在 07 前不可提交。前端禁用连点，结果不明时先查单。

`GET /api/reservations/my`、`GET /api/reservations/{id}` 分别提供本人列表与详情。`GET /api/admin/reservations` 在授权集合内按场地、时间和状态筛选。`PUT /api/reservations/{id}/cancel` 校验归属、状态和提前量，记录操作人及原因，转 `CANCELLED`。后台取消另校验操作授权。不因关闭前端页面取消预约。

### 同时提交

1. 事务按固定顺序对学生行、场地行执行 `SELECT ... FOR UPDATE`。锁学生以防同一人同时抢不同场地。统一涉及的锁顺序为学生、场地、预约、支付、退款，可跳过无需的前序锁，禁止逆序获取。
2. 获锁后读取当前时间，用当前读复核账号、场地、开放、维护、规则和价格。按 venue_id、user_id 分别查占用，避免复用锁前快照。对同一学生按 Q4 单独查询左右相邻预约，桥接已有订单也不能超过连续两小时。
3. 按以下条件筛选有效交叉区间，分别追加场地或用户过滤。

   ```sql
   start_time < :newEnd AND end_time > :newStart
   AND (status = 'CONFIRMED'
        OR (status = 'PENDING_PAYMENT' AND expire_time > :now))
   ```

   已到期占用不等待清扫。冲突返回 409 并刷新可选区间。
4. 写唯一编号、场地名称、时段和价格快照后提交。插入异常整体回滚。取消也要与下单在场地上互斥，条件更新原状态，重复操作不再释放或写入第二条记录。

[决策记录](O-待确认问题.md) 涉及 Q1 开放和计价粒度、Q4 预约上限与日期窗口。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

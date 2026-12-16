# 07 收费预约与模拟支付 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　07 收费预约与模拟支付 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

预约服务同时创建占位和首笔支付尝试，模拟渠道的服务端结果与到期任务竞争同一预约的状态更新，订单中心再查终态。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 预约服务 | `J/reservation/ReservationService.java` | 接入收费与未付取消 | 修改 |
| 支付接口与服务 | `J/payment/PaymentController.java`、`PaymentService.java`、`MockPaymentService.java` | 尝试管理与模拟核验 | 新增 |
| 清扫任务 | `J/payment/ExpireReservationTask.java` | 查找到期预约并逐单关闭 | 新增 |
| 数据表 | `venue`、`reservation`、`payment_order` | 占位、期限、支付流水 | 复用 |
| 支付页面 | `W/views/student/payment/`、`W/views/admin/payment/`、`W/api/payment.ts` | 支付、倒计时、查账 | 新增 |

## 处理流程与边界

### 接口与状态

- 扩展 `POST /api/reservations`。在 06 事务内重新计价，收费返回 `PENDING_PAYMENT`、expireTime、paymentId、amount。首笔支付 `PENDING`，首笔尝试键由服务端生成。任一写入失败均回滚。若价格相较页面确认金额改变，建议要求重新确认，服务端始终独立计价。
- `POST /api/payments` 输入 reservationId 和本次尝试的 requestKey，已有未决单则返回原单。仅失败且未到期才新建尝试，重放同一键返回原结果。建议在 01 基线或追加迁移中以 (reservation_id,request_key) 去重，成功后不再创建付款。
- `POST /api/payments/mock` 输入 paymentId 和模拟场景。仅演示环境可调用，服务端核实身份、关联、金额、状态和截止时间，从内部模拟模块取得结果。禁止客户端直接设置付款状态。`GET /api/payments/{id}` 返回 paymentNo、reservationId、status、amount、paidAt。后台建议 `GET /api/admin/payments` 独立校验财务查看权限。
- 成功时在同一事务写 `SUCCESS`、paidAt 和 `CONFIRMED`。失败仅该尝试转 `FAILED`，预约仍待支付，期限不延长。未付款取消时预约转 `CANCELLED`，未决支付转 `CLOSED`，失败尝试保留。已付取消入口到 08 再启用。

### 截止时间与竞争

按场地、预约、支付顺序锁定相关行。获锁后读取服务端时间并复核来源状态。已记录的成功通知幂等返回，不按当前时间回退已确认单。未决单仅 `now < expireTime` 可支付。到点及以后转 `EXPIRED`，未决支付关为 `CLOSED`，即使所有尝试均已失败也需释放预约。清扫按预约的状态和截止时间扫描，逐单复核，关闭结果先提交再返回超时提示。

在抢订、支付、取消或清扫并发时，只允许满足前置状态的一方更新。已关闭或已失效的支付结果不能重新占位。模拟环境记录异常结果，未来真实渠道如发生迟到实扣，须核实流水并退款，留到真实接入阶段。页面倒计时结束、网络中断或刷新均重查服务端，不能自行宣告成功。

[决策记录](O-待确认问题.md) 涉及 Q1 开放和计价粒度、Q2 临近开场的支付期限、Q5 未付单的自主取消。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

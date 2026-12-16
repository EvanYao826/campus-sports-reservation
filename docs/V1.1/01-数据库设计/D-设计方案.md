# 01 数据库设计 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　01 数据库设计 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

先按下列字典建立 ER 关系，再把约束落到 MySQL 8 脚本，以样例验证唯一性和历史快照。脚本交给 02 的迁移入口。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 关系图和字典 | `docs/database/er.md`、`docs/database/dictionary.md` | 记录字段含义、约束、索引与变更原因 | 新增 |
| 建表脚本 | `DB/V1__baseline.sql` | 唯一一份初始建表来源，01 可单独执行 | 新增 |
| 验证脚本 | `docs/database/fixtures.sql`、`docs/database/checks.sql` | 隔离样例与反例 | 新增 |
| 身份表 | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`venue_manager` | 账号与场地范围 | 新增 |
| 资源表 | `venue_category`、`venue`、`venue_schedule`、`venue_price_rule` | 资源、开放与定价 | 新增 |
| 履约表 | `reservation`、`reservation_checkin`、`reservation_review` | 占用和使用记录 | 新增 |
| 账务表 | `payment_order`、`refund_order` | 尝试、收款、退款 | 新增 |
| 运营表 | `venue_maintenance`、`sys_notice` | 维护、公告 | 新增 |
| 候选表 | `reservation_policy`、`user_notice` | 可调规则和个人通知，需与核心表分列 | 建议增补 |

## 处理流程与边界

### 核心关系草图

```mermaid
erDiagram
  sys_user ||--o{ sys_user_role : has
  sys_role ||--o{ sys_user_role : assigned
  sys_role ||--o{ sys_role_permission : grants
  sys_permission ||--o{ sys_role_permission : includes
  sys_user ||--o{ venue_manager : manages
  venue ||--o{ venue_manager : scoped
  venue_category ||--o{ venue : groups
  venue ||--o{ venue_schedule : opens
  venue ||--o{ venue_price_rule : prices
  venue ||--o{ venue_maintenance : closes
  sys_user ||--o{ venue_maintenance : operates
  sys_user ||--o{ reservation : books
  venue ||--o{ reservation : reserves
  reservation ||--o{ payment_order : attempts
  payment_order ||--o{ refund_order : refunds
  reservation ||--o| reservation_checkin : checkin
  reservation ||--o| reservation_review : review
  sys_user ||--o{ reservation_checkin : verifies
  sys_user ||--o{ reservation_review : writes
  sys_user ||--o{ sys_notice : publishes
```

### 字段与约束工作底稿

以下为设计输入。实体主键建议 `id BIGINT`，关联表用复合主键。所有关联 ID 用 BIGINT，指向相应主键，历史记录限制级联删除。实体带 `created_at`、`updated_at DATETIME`。状态建议 `VARCHAR(32)`，金额统一 `DECIMAL(10,2)`，时点用 `DATETIME`，日历用 `DATE`，日内时刻用 `TIME`。除标明可空外建议必填。枚举和操作人字段随阶段设计核对。

| 表 | 关键字段建议 | 约束与索引 |
| --- | --- | --- |
| sys_user | username VARCHAR(64)、password VARCHAR(255) 存哈希、real_name VARCHAR(64) 可空、student_no VARCHAR(32) 后台可空、status | username、student_no 分别唯一，学生学号必填 |
| sys_role | role_code VARCHAR(32)、role_name VARCHAR(64) | role_code 唯一 |
| sys_permission | permission_code VARCHAR(80)、permission_name VARCHAR(64)、type VARCHAR(32) | permission_code 唯一 |
| sys_user_role | user_id、role_id | 联合主键 |
| sys_role_permission | role_id、permission_id | 联合主键 |
| venue_manager | user_id、venue_id | 联合主键，反向索引 (venue_id,user_id) |
| venue_category | category_name VARCHAR(64)、description TEXT 可空、status | 分类名唯一建议 |
| venue | category_id、venue_name VARCHAR(128)、location VARCHAR(255)、description TEXT 可空、status、pricing_type VARCHAR(8) | (category_id,status)，FREE 或 PAID |
| venue_schedule | venue_id、week_day TINYINT、start_time TIME、end_time TIME、status | (venue_id,week_day,start_time)，起点早于终点 |
| venue_price_rule | venue_id、week_day TINYINT、start_time TIME、end_time TIME、unit_price、unit_minutes INT、effective_date、end_date 可空 | (venue_id,week_day,effective_date)，单价、单位分钟为正 |
| reservation | reservation_no VARCHAR(32)、user_id、venue_id、venue_name_snapshot VARCHAR(128)、start_time、end_time、price_snapshot JSON、amount、status、expire_time 可空、cancel_reason VARCHAR(255) 与 cancelled_by 可空 | 编号唯一，(user_id,created_at)、(user_id,start_time,end_time)、(venue_id,start_time,end_time)、(status,expire_time) |
| reservation_checkin | reservation_id、checkin_time、operator_id | reservation_id 唯一 |
| reservation_review | reservation_id、user_id、rating TINYINT、content TEXT | 建议每单一评，reservation_id 唯一 |
| payment_order | payment_no VARCHAR(32)、reservation_id、amount、request_key VARCHAR(64)、payment_method VARCHAR(32)、status、paid_at 可空 | 编号唯一，(reservation_id,request_key) 唯一，(reservation_id,status)，收款唯一保护见下 |
| refund_order | refund_no VARCHAR(32)、payment_id、cancel_reservation_id、amount、reason VARCHAR(255)、status、refunded_at 可空 | 编号唯一，(payment_id,status)，cancel_reservation_id 唯一，校验与支付所属预约一致 |
| venue_maintenance | venue_id、start_time、end_time、reason VARCHAR(255)、status、operator_id | (venue_id,start_time,end_time) |
| sys_notice | title VARCHAR(128)、content TEXT、status、publish_time 可空、operator_id | (status,publish_time) |

建议在支付表增加可空生成列，已收款时取 `reservation_id`，否则为 NULL，建立唯一索引。以不可清空的 `paid_at` 识别已收款，确保退款中和已退款仍受约束。尝试去重和单次退款键见 [07 支付](../07-收费预约与模拟支付/D-设计方案.md) 和 [08 退款](../08-取消与退款/D-设计方案.md)。区间交叉及累计退款额交由事务检查，单个普通唯一索引无法覆盖任意区间。

候选配置表按场地关联，包含预约天数、时长上下限、取消提前量及支付有效期。候选通知表关联用户、维护与预约，按三者去重。若采纳需在正式字典、ER 图及迁移中同步，保持公告与个人通知隔离。

[决策记录](O-待确认问题.md) 涉及 Q1 开放和计价粒度、Q3 人工取消与退款范围、Q4 预约上限与日期窗口。按 2026-12-16 采纳的方案 A 验收。

按 [测试矩阵](T-测试边界.md) 验证。

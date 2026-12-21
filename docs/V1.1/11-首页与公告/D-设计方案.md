# 11 校园活动中心与首页公告 · 设计方案

> V1.1 · 待独立评审 · 最后更新 2026-12-17
>
> 范围　11 校园活动中心与首页公告 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

首页继续展示场地和近期活动。学生端沿用活动中心入口。后台侧栏分别提供「活动审核」和「公告管理」，仅系统管理员可进入公告管理。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 服务 | `J/notice/NoticeController.java`、`J/venue/HomeService.java` | 控制发布与查询 | 新增 |
| 表 | `sys_notice`、`venue_category`、`venue`、`reservation` | 读公告和聚合热度 | 复用 |
| 页面 | `W/Venues.vue`、`W/Activities.vue`、`W/Announcements.vue`、`W/AdminAnnouncements.vue` | 首页、活动与公告 | 复用 |

## 处理流程与边界

建议 `GET /api/home` 返回 categories、popularVenues、notices。热度示例按最近 7 天创建、当前已确认或已完成的预约数降序，平局按场地 ID 排序，停用场地排除。无热度数据时保留分类入口。首页不保证时段可用，点击后按日期重查。

建议 `/api/admin/notices` 由 ADMIN 维护 title、content、status、publishTime。只展示已发布且发布时间不晚于当前时间的记录，按时间倒序。公告详情也检查可见性。首页在窄屏按纵向布局，空公告不阻止选场。

按 [需求验收表](R-需求文档.md) 验证。

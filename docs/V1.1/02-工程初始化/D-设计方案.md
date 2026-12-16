# 02 工程初始化 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　02 工程初始化 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

## 阅读摘要

Vite 代理转发开发请求，Spring Boot 读取测试库并返回最小健康结果，Vue 展示连接状态。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 工程 | `B/pom.xml`、`B/mvnw`、`J/SportsApplication.java`、`B/src/main/resources/application.yml` | 建立构建、隔离配置和启动入口 | 新增 |
| 健康接口 | `J/common/HealthController.java`、`API` | 检查数据库连接 | 新增 |
| 客户端 | `F/package.json`、`F/vite.config.ts`、`W/App.vue`、`W/api/http.ts`、`W/router/index.ts` | 页面、代理和统一请求 | 新增 |
| 环境 | `DB/V1__baseline.sql`、`docs/deployment/local.md` | 加载既有基线、记录启动方法 | 复用及新增 |

## 处理流程与边界

建议选 JDK 17、Maven Wrapper 与 pnpm，搭建 Spring Boot 3、MyBatis-Plus、Vue 3、TypeScript、Element Plus、Pinia。启动时在隔离库应用 01 迁移，禁止测试配置指向正式数据。配置样例只写变量名。

`GET /api/health` 建议仅开发环境提供，成功返回 `{"status":"UP"}`，数据库不可用返回 503，页面可重试且不显示连接串。为后续登录、学生和后台保留独立布局，初始化 OpenAPI 示例及通用错误处理。

按 [需求验收表](R-需求文档.md) 验证。

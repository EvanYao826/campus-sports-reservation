# 03 账号与权限 · 设计方案

> V1.1 · 首轮范围已评审 · 最后更新 2026-12-16
>
> 范围　03 账号与权限 · 依赖　[阶段需求](R-需求文档.md) 和 [总体设计](../D-设计方案.md)

当前实现与接口以[第一批后台验收](../../第一批后台验收.md)和[验证码注册与资料保护](../../验证码注册与资料保护.md)为准。下方为初始规划。

## 阅读摘要

登录页向认证入口提交账号，由后端核验密码并建立会话，后台按角色功能和场地关联共同决定可访问资源。

## 设计对象登记表

[路径简写与公共契约](../D-设计方案.md) 适用于下列规划对象。变更相对前置阶段计算。

| 类型 | 路径或符号 | 责任 | 变更 |
| --- | --- | --- | --- |
| 认证与账号 | `J/security/SecurityConfig.java`、`J/user/AuthController.java`、`J/user/UserService.java` | 登录、资料和账号状态 | 新增 |
| 授权 | `J/role/RoleService.java`、`J/security/VenueScope.java` | 角色权限与资源过滤 | 新增 |
| 数据表 | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`venue_manager` | 用户、角色、权限、场地关联 | 复用 |
| 页面与状态 | `W/views/student/profile/`、`W/views/admin/user/`、`W/views/admin/system/`、`W/views/Login.vue`、`W/stores/auth.ts` | 认证、改密与授权入口 | 新增 |

## 处理流程与边界

1. `POST /api/auth/register` 必填 username、studentNo、password 字符串。校验后以 BCrypt 保存哈希，在同一事务写用户及 STUDENT，唯一冲突返回 409，拒绝客户端自授角色。
2. `POST /api/auth/login` 接受 username、password，返回用户摘要、角色和可用功能。建议使用服务端会话与 HttpOnly Cookie，写操作校验 CSRF。`POST /api/auth/logout` 使会话失效。`GET/PUT /api/users/me` 只读写本人允许的资料字段，改密另验旧密码。
3. 建议 `/login` 服务学生，`/admin/login` 为两类后台人员共用。`/api/admin/users`、`/api/admin/roles` 提供账号启停、角色分配、功能授权及管理范围配置，仅 ADMIN 可写。首个管理员由部署时单独初始化，凭据不入仓库。
4. 通过测试场地样例验证管理范围。禁用、撤权后重新请求立即复核有效权限，后台菜单刷新，直接调用也拒绝。后续模块复用同一个范围判断。

按 [测试矩阵](T-测试边界.md) 验证。

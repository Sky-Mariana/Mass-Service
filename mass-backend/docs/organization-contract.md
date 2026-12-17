# 公司组织快照契约

公司实际接口规范尚未提供。`OrganizationProvider` 将其转换为以下 JSON 契约；HTTP 适配器要求 HTTPS，文件适配器读取管理员指定文件。该示例仅说明格式，工程不会自动导入这些示例记录。

```json
{
  "complete": false,
  "departments": [
    {"externalId": "department-id", "parentExternalId": null, "name": "部门名称", "active": true}
  ],
  "users": [
    {"externalId": "leader-id", "accountName": "company-leader", "displayName": "负责人", "departmentExternalId": "department-id", "avatarUrl": null, "active": true, "roles": ["PRODUCT_LEADER"]},
    {"externalId": "product-id", "accountName": "company-product", "displayName": "产品经理", "departmentExternalId": "department-id", "avatarUrl": null, "active": true, "roles": ["PRODUCT_MANAGER"]}
  ],
  "productLines": [
    {"code": "LINE_A", "name": "产线名称", "leaderExternalUserId": "leader-id", "active": true, "memberExternalUserIds": ["product-id"]}
  ]
}
```

外部标识必须稳定，不用名称关联。固定角色仅允许 PRODUCT_MANAGER、PRODUCT_LEADER、DEVELOPER、TESTER。成员必须是有效产品经理，Leader 必须有效且有产品 Leader 角色。

complete 为 true 表示成功取得本数据源的全量部门、用户及全部 Mass 产线映射；缺失记录会停用，保留历史外键引用。只应由受信任的集成端确认完整性后设置。单一来源负责本期产线映射；不同时接入多个相互覆盖的完整产线来源。

complete 为 false 表示增量，不停用快照中未包含的用户、部门或产线。所包含用户的 roles 和所包含产线的 memberExternalUserIds 仍代表该对象的完整映射集合。

同步先校验字段和重复标识，再在事务内验证引用、部门环和业务角色。任一步失败整体回滚。停用用户不得登录或执行操作；成功提交后撤销会话及连接。当前已提交的审批人快照保持不变，变更须执行显式维护命令并审计。

账号创建或重置单独通过 maintenance 命令执行。此快照不含登录密码、会话 Token 或公司认证凭据。

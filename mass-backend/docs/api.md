# HTTP 接口约定

统一前缀 /api/v1。除登录和显式开放的本机管理端点外，业务请求都带 Authorization: Bearer TOKEN。

响应格式为 {code,message,data,traceId,timestamp}，成功 code=0。分页 data 包含 page、pageSize、total、items。ID、Long 版本与外键序列化为字符串；业务时间是 ISO 8601 带时区格式，日期为 YYYY-MM-DD。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| POST | /auth/login | username、password，返回 token、expiresAt 和 user |
| POST | /auth/logout | 撤销当前会话并关闭对应连接 |
| GET | /auth/me | 当前用户和角色 |
| GET | /product-lines/available | 当前产品经理可提报产线 |
| GET | /dashboard/summary、/dashboard/todos | 权限内统计及待办 |
| GET | /requirements | page、pageSize、keyword、status、productLineId |
| GET | /requirements/{id} | requirement 和 availableActions |
| POST | /requirements | content 与 operationKey |
| POST | /requirements/{id}/resubmit | content、submissionNo、rowVersion、operationKey |
| POST | /requirements/{id}/approve、/reject | submissionNo、rowVersion、operationKey；驳回额外 rejectionReason |
| GET | /approvals/pending、/reviews/pending | 对应待办分页 |
| POST | /approvals/batch-approve、/batch-reject | items 中每条 requirementId 和 decision；可选 sharedRejectionReason |
| POST | /requirements/{id}/urge | submissionNo、operationKey |
| POST | /requirements/{id}/review-result | submissionNo、roundNo、rowVersion、operationKey、result、resultNote |
| GET | /requirements/{id}/submissions、/events、/review-rounds | 提交、事件及评审历史 |
| GET | /notifications | page、pageSize、可选 unread=true；按 createdAt、notificationId 倒序返回当前用户消息 DTO |
| GET | /notifications/unread-count | data 为 {"count": N}，当前用户持久化未读数量 |
| PATCH | /notifications/{notificationId}/read、/notifications/read-all | 无请求体；幂等标记当前接收人消息已读，data 为 null |

首次提报示例：

```json
{
  "content": {
    "productLineId": "1",
    "title": "需求名称",
    "businessParty": "业务方",
    "businessDemand": "业务诉求",
    "documentUrl": "https://example.com/document",
    "expectedLaunchStartDate": "2026-12-20",
    "expectedLaunchEndDate": "2026-12-25",
    "reviewScheduledAt": "2026-12-12T10:00:00+08:00"
  },
  "operationKey": "client-generated-unique-key"
}
```

操作结果包含 requirementId、requirementNo、status、rowVersion、submissionNo、roundNo、serverTime；加急额外返回 nextAllowedAt。后续审批或评审应使用最新返回的批次、轮次和版本。加急成功也会增加版本，客户端需更新本地状态。

operationKey 限制为最多100个 ASCII 字符，可包含字母、数字、点、下划线、冒号和短横线。同一请求重试必须沿用原键与原内容；换用同一键提交不同内容返回409。同一键成功重试返回原操作结果快照。

批量审批示例：

```json
{
  "items": [
    {"requirementId": "1", "decision": {"submissionNo": 1, "rowVersion": "0", "operationKey": "batch-row-1"}}
  ],
  "sharedRejectionReason": "需补充业务说明"
}
```

result 仅允许 PASSED 或 FAILED。客户端不得直接修改主状态。

错误 HTTP 状态：400 参数错误、401 未认证、403 无权操作、404 不存在或不可见、409 状态/版本/幂等冲突、429 加急冷却或登录限流、500 服务异常；认证存储暂不可用返回503。批量部分成功返回200并给出逐条结果。403不用于绕过历史、列表或消息的数据范围检查。

## 通知与离线恢复

后端与仓库 [通知前后端对接约定](../../dev-resources/v0.0.1/通知前后端对接约定.md) 对齐。负责人和产品经理的所有已确认业务通知均先落库，生成消息不依赖接收人是否在线。消息、已读状态及未读数量均以数据库为准。

`GET /notifications/unread-count` 返回示例：

```json
{"code":0,"message":"成功","data":{"count":3},"traceId":"request-trace","timestamp":"2026-12-11T07:00:00Z"}
```

`GET /notifications?unread=true&page=1&pageSize=1` 返回最新未读消息，`total` 是当前账号的未读总数。`GET /notifications?page=1&pageSize=10` 查询包含已读在内的消息历史。

消息项和 WebSocket 通知统一使用以下字段：

```json
{
  "notificationId":"1234567890123456789",
  "requirementId":"1234567890123456000",
  "eventType":"URGED",
  "title":"需求加急提醒",
  "body":"需求名称 · 请优先处理",
  "createdAt":"2026-12-11T07:00:00Z",
  "read":false
}
```

`read` 由 `read_at` 推导，`eventType` 和 `requirementId` 联查业务事件获得。ID 是字符串，时间带时区。列表按 `createdAt DESC, notificationId DESC` 稳定分页。读取列表、查询数量、推送成功、显示弹窗都不会自动已读；只有用户打开消息或点击全部已读后调用 PATCH，才更新持久化的首次已读时间。重复 PATCH 不覆盖首次已读时间。

前端在登录、恢复会话、连接建立或重连、网络恢复、回到前台时补查未读，登录期间每30秒补查。历史未读合并提示，不逐条弹出；退出或切换账号时清理前端去重状态。

Electron WebSocket 使用 `/ws/notifications`，不带 API 前缀；握手头携带 Bearer Token。服务端只向目标账号的有效连接推送连接建立后的新通知，不在新连接上重放离线历史；断线期间消息通过 REST 恢复。客户端按 notificationId 去重，推送和 REST 使用相同消息主键。支持 WebSocket ping/pong 控制帧，未定义 JSON 心跳包。

浏览器预览使用 REST 补查及轮询，不在 WebSocket URL 中传递 Token。浏览器实时推送所需的 Cookie 或短期票据鉴权需另行约定。

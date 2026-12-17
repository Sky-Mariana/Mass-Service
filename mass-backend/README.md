# Mass 后端工程

本目录是独立的 Spring Boot 工程，使用 **JDK 21、Spring Boot 3.5.16、Maven**。业务依据为仓库 `dev-resources/` 中的产品侧 PRD、2026-12-09 SQL 和后端技术方案。PRD 与 SQL 不一致时遵循已确认 SQL；JDK 版本按本次开发指示改为 21。

实现范围包括公司组织缓存、本地登录、产线归属、需求提报与重提、单条和批量审批、多轮评审、加急、超时提醒、事件历史、站内消息、WebSocket、仪表盘及管理员维护命令。保留 13 张业务表，不增加草稿或研发、测试、上线状态；不接入邮件、飞书或短信发送。

## 目录与命名

Java 根包为 `com.mass`，统一按类型分层，业务接口与实现分别归类。

```text
com.mass
├── controller       # HTTP 接口入口
├── service          # 业务接口及会话存储接口
│   └── impl         # ServiceImpl 和 Redis 会话实现
├── config           # 框架配置与配置属性
├── common           # 通用能力
│   ├── exception    # 业务异常与统一异常处理
│   ├── filter       # 请求追踪过滤器
│   ├── response     # 统一响应与分页结果
│   └── util         # 通用工具
├── entity           # 数据库实体
├── mapper           # MyBatis 数据访问接口
├── dto              # 接口请求及响应
├── enums            # 业务枚举
├── model            # 内部数据模型
├── policy           # 权限与状态策略
├── security         # Bearer 认证过滤器
├── integration      # 公司组织接入接口及适配器
├── job              # 定时任务
├── websocket        # 通知连接处理器
└── command          # 管理员维护命令
```

业务调用通过 Service 接口注入，具体实现放在 `service/impl`，例如 `AuthService` 与 `AuthServiceImpl`。会话存储接口为 `TokenSessionStore`，Redis 实现为 `RedisTokenSessionStoreImpl`。Mapper XML 位于 `resources/mappers/`。

类、接口、枚举和记录使用中文类型注释。方法注明所属类及用途，复杂方法说明关键依赖、事务和并发处理。HTTP Controller 委托 Service 执行业务。

方法显式声明访问权限：Controller、Service/Mapper 接口和配置类的 Bean 工厂方法统一使用 `public`，内部辅助方法使用 `private`，已有框架回调保留相应的 `protected` 声明。

## 本地启动

需要 JDK 21、MySQL 8.0.16+ 和 Redis。仓库带 Maven Wrapper；IDEA 直接导入本目录的 `pom.xml`，Project SDK 与 Maven Runner 均选择 JDK 21。

先由数据库管理员创建空库，例如 `mass_quality`。应用启动时 Flyway 创建 13 张业务表及迁移历史表。不要对已执行原始 SQL 的库直接开启自动 baseline；旧库需先核对表结构并明确迁移起点。

`src/main/resources/db/migration/V1__initial_schema.sql` 是 Flyway 的第一个数据库结构迁移脚本，由已确认的 SQL 设计拆出建表部分。文件名中 `V1` 表示版本 1，双下划线 `__` 是版本与说明的分隔符，`initial_schema` 表示初始表结构。

这个脚本创建 13 张业务表及其索引、外键和检查约束，不创建数据库本身，也不插入演示账号。Flyway 额外维护 `flyway_schema_history`，记录迁移版本、执行状态及校验信息。启动时先校验历史，再按版本执行尚未应用的迁移；已经应用或登记为基线的 V1 不会每次启动重新建表。

脚本进入已使用环境后应保持原样。后续改表应新增例如 `V2__add_requirement_field.sql` 的版本脚本，而不是修改 V1 或手工重复执行它。本次配置说明仅增加注释，保留 V1 脚本原文。各项启动和业务参数的中文说明见 `application.yml`，维护模式、Maven、Nginx 和 Docker 配置也附有用途注释。

在当前终端设置环境变量，密码通过终端输入或本机运行配置传入：

```sh
export MASS_DB_URL='jdbc:mysql://127.0.0.1:3306/mass_quality?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8'
export MASS_DB_USERNAME=root
read -s 'MASS_DB_PASSWORD?MySQL password: '
export MASS_DB_PASSWORD
export MASS_REDIS_HOST=127.0.0.1
export MASS_REDIS_PORT=6379
export MASS_API_DOCS_ENABLED=true
./mvnw spring-boot:run
```

以上密码输入示例适用于本项目使用的 zsh。Redis 如有密码，通过 `MASS_REDIS_PASSWORD` 传入。禁止把密码、原始 Token、完整登录请求写入日志或提交配置。

HTTP 默认 `http://localhost:8080`，OpenAPI 为 `/v3/api-docs`，Swagger UI 为 `/swagger-ui/index.html`。管理端口默认只监听 `127.0.0.1:8081`，提供 `/actuator/health` 和 `/actuator/prometheus`。生产环境关闭文档，API 和 WebSocket 经 HTTPS/WSS 反向代理。

系统没有默认账号，也不插入模拟组织或业务数据。首次使用需导入公司组织和产线，再发放本地凭据。

## 公司组织接入和管理员维护

公司真实接口尚未提供，接入边界为 `OrganizationProvider`。现有两个适配器：

- HTTPS 公司网关：配置 `MASS_ORG_URL` 和可选 `MASS_ORG_TOKEN`；返回 [组织快照契约](docs/organization-contract.md)。
- 管理员审核后的外部 JSON 文件：配置 `MASS_ORG_SNAPSHOT_FILE`，文件内容同一契约；文件不放入源码。

`MASS_ORG_SOURCE` 为稳定来源代码，默认 `company`。配置 `MASS_ORG_ENABLED=true` 才开启周期同步。完整快照成功后才停用缺失用户；增量快照不会停用未包含用户。产线成员集合对所包含产线是完整集合。用户停用和角色变化会撤销会话并关闭连接。

```sh
./mvnw package -DskipTests
java -jar target/mass-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=maintenance --mass.maintenance.action=sync-organization
```

发放或重置凭据必须定位已有有效公司用户。通过终端设置 `MASS_INITIAL_PASSWORD`，至少 12 个字符且 UTF-8 编码不超过 BCrypt 的 72 字节限制：

```sh
read -s 'MASS_INITIAL_PASSWORD?Initial password: '
export MASS_INITIAL_PASSWORD
java -jar target/mass-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=maintenance --mass.maintenance.action=set-password --mass.maintenance.source-system=company --mass.maintenance.external-user-id=COMPANY_USER_ID --mass.maintenance.username=LOGIN_NAME
unset MASS_INITIAL_PASSWORD
```

维护模式不启动 HTTP 服务，执行结束后关闭上下文。当前已提交需求保持提交时指派审批人。若需迁移某条待审批需求，管理员明确执行审计迁移：

```sh
java -jar target/mass-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=maintenance --mass.maintenance.action=migrate-approver --mass.maintenance.requirement-id=REQUIREMENT_ID --mass.maintenance.approver-user-id=LEADER_USER_ID
```

## 关键业务约定

- 登录用户名区分大小写；随机 Token 在 Redis 中只保存摘要，默认 8 小时有效，支持退出和按用户撤销。
- 权限按角色、数据范围与状态组合，多角色取各角色有权范围的并集。产品经理查看自己的需求，Leader 依据当前提交记录的指派关系查看，研发和测试从待评审起可见。历史和统计复用同一范围。
- 重提保留原 ID、编号及加急时间，提交批次递增；每批次保留内容和审批阈值快照。
- 审批与评审使用行锁和版本；批量审批逐条独立事务、允许部分成功。
- 评审结果仅提需人录入；失败继续下一轮，通过结束。无通用改状态或物理删除接口。
- 操作键按用户、动作及业务对象限定；同键同内容重放原结果，同键不同内容返回 409。首次提报以全局唯一事件键及完整事务回滚解决并发重试，未新增幂等表。
- 加急冷却跨重提保留，服务端锁内校验至少 30 秒。
- 审批超过提交时快照阈值后，每批次生成一次事件，同时分别通知 Leader 与提需人；超时不改变需求状态。待审批列表优先展示超时项，其次展示有效加急项。
- 业务、事件、消息和投递任务同事务。投递用 SKIP LOCKED、独立认领令牌、租约恢复和有限退避重试。离线以站内消息补偿；SENT 仅表示已发往客户端通道。
- 时间存 UTC，接口使用带时区时间；日期使用 LocalDate；Long 标识及版本序列化字符串。
- 一期单实例；扩容前需实现 WebSocket 跨实例路由。

技术方案中的未决规则已通过配置隔离，当前开发默认值见 [待接入和待确认项](docs/implementation-decisions.md)，不能视为新增的产品确认。

## 接口与客户端推送

[接口说明](docs/api.md) 给出路径、请求和错误约定。运行时 OpenAPI 生成实际 HTTP 入参契约。

通知协议遵循 [通知前后端对接约定](../dev-resources/v0.0.1/通知前后端对接约定.md)。未读数量返回 `data.count`，消息列表使用 `unread=true` 筛选，消息 DTO 包含 notificationId、requirementId、eventType、title、body、createdAt、read。已读操作返回 `data: null`。

负责人和产品经理离线时也持久化消息；登录、恢复会话、断线重连、网络恢复、回到前台及已登录期间每30秒，由前端补查未读并合并提示。查询和推送不自动已读，已读状态只由显式 PATCH 保存。

WebSocket 路径为 `/ws/notifications`，握手需带 `Authorization: Bearer TOKEN`，Origin 需在 `MASS_ALLOWED_ORIGINS` 中。Electron 使用支持自定义握手头的连接方式，服务端响应 ping/pong 控制帧。连接只接收建立后的新通知，历史由 REST 补偿。客户端按 notificationId 去重。浏览器预览使用 REST 补查和轮询；浏览器实时鉴权的 Cookie 或短期票据方案尚未约定，不把 Token 放到 URL。

## 构建与验证

```sh
./mvnw test
./mvnw verify
```

单元测试不依赖数据库；MySQL 集成测试在 Docker 可用时自动使用 Testcontainers，或显式指定本机测试库。Redis 与真实 HTTP/WebSocket 测试需显式提供本机 Redis 端口。

本机数据库凭据保存在仓库外、权限为 600 的配置文件，内容采用 `user=...` 和 `password=...`，不提交该文件：

```sh
./mvnw verify -Dmass.test.credentials=/ABSOLUTE/PATH/mysql-test.properties -Dmass.test.jdbc-url='jdbc:mysql://127.0.0.1:3306/mass_quality_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true' -Dmass.test.redis-port=6379
```

测试库必须已经存在且名称以 `_test` 结尾，测试会删除该库内 Mass 业务表的数据并写入测试场景。Redis 测试使用 15 号库和随机独立前缀，只删除自己创建的键，不执行 FLUSHDB/FLUSHALL。未提供可用基础设施时，相应集成测试会跳过；单元测试通过不代表集成测试已运行。

当前验证包含状态机、权限、旧批次、并发审批、并发加急、首次提报幂等竞争、批量部分成功、事务回滚、超时去重、Outbox 过期租约恢复、离线有限重试、组织回滚、用户停用、真实 Redis 限流/撤销/过期，以及真实 HTTP 登录、WebSocket 投递和退出断连。通知验收另外覆盖负责人离线接收提报/加急、产品离线接收审批结果、投递耗尽后仍能恢复未读、双方已读隔离、稳定分页、操作幂等、推送后再登录仍未读、未提交事务不可见、新连接不重放历史及 ping/pong 心跳。

本地控制台默认使用 Spring Boot 彩色文本日志，按行展示时间、INFO/WARN/ERROR 级别、线程、类名和 traceId；无请求上下文时 traceId 为 none。需要结构化日志采集时设置 `MASS_LOG_FORMAT=ecs` 切换为 ECS JSON。终端不支持颜色时可设置 `MASS_LOG_ANSI=never`。

Prometheus 提供 HTTP 延迟直方图和 `mass_notification_delivery` 状态计数。死锁、数据库连接和服务错误结合 MySQL 与应用日志监控。容量与生产负载尚未验证。

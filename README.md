# ShortLink 短链接服务

基于 Spring Boot、MyBatis 和 MySQL 的短链接后端学习项目，目前实现创建短链接、数据库保存、列表查询和访问跳转。

## 已实现功能

- `POST /api/links`：接收 JSON，校验原网址和有效期，生成 7 位 Base62 短码并保存数据库。
- `GET /api/links`：查询全部短链接，包含停用和过期记录，按 ID 倒序返回；无记录时 `data` 为 `[]`，当前不分页。
- `PATCH /api/links/{id}`：传入 `{"enabled":false}` 停用，`{"enabled":true}` 重新启用，返回更新后的记录。重复设置相同状态仍成功；重新启用不延长有效期。
- `GET /s/{shortCode}`：查询映射并返回 302 重定向；不存在、停用、过期分别返回 404、403、410。
- 创建、列表和错误响应使用统一的 `Result`；重定向成功时通过 `Location` 响应头跳转，没有 JSON 响应体。
- 数据库唯一索引防止短码重复，发生冲突时最多尝试 5 次。

## 本地运行

1. 安装 JDK 17 或以上、Maven 和 MySQL 8.0.16 或以上。
2. 创建 `shortLink` 数据库（名称与 `application.yml` 保持一致），并在该数据库中执行 `src/main/resources/db/schema.sql`。脚本建立短链接表和用户表、初始化开发用户 Guts，并为已有短链接补充创建人字段、回填空创建人、设置非空约束和索引。重复执行保留已有账号和已经分配的创建人。
3. 在 `application.yml` 中核对数据库地址及用户名，在启动环境中设置 `DB_PASSWORD`。不要将真实密码提交到仓库。
4. 运行 `ShortLinkApplication`，服务默认监听 `http://localhost:8080`。

使用自定义域名时，通过 `short-link.base-url` 配置生成短链接的地址前缀。

创建请求示例：

```http
POST /api/links
Content-Type: application/json
```

```json
{
  "originalUrl": "https://example.com",
  "expiresAt": null
}
```

`expiresAt` 可以省略或为 `null`，表示长期有效；非空时格式为 `yyyy-MM-dd HH:mm:ss`，按服务器本地时间解释，必须晚于当前时间。

创建响应包含数据库 `id`，可直接用于启用/停用；所有接口的日期字段统一使用 `yyyy-MM-dd HH:mm:ss`。状态修改的 `id` 必须为正整数，`enabled` 必填且不可为 `null`。参数错误返回 400，记录不存在返回 404。

## 验证

```powershell
mvn test
```

测试验证参数校验、响应结构、短码重试、空列表、状态修改以及跳转行为。完整流程测试通过 H2 内存数据库的 MySQL 兼容模式执行实际 MyBatis SQL，并使用实际事务服务验证创建 → 列表 → 停用 → 访问失败 → 启用 → 恢复跳转。测试无需本机 MySQL 或数据库密码；部署前仍需在目标 MySQL 上联调，H2 不等同于 MySQL。

## Apifox 接口文档

`docs/openapi.json` 包含与当前代码对应的请求、响应、模型和示例，可作为 OpenAPI 3 格式导入 Apifox。

| 分类 | 接口 |
| --- | --- |
| 短链接管理 | `POST /api/links` 创建短链接、`GET /api/links` 查看所有短链接、`PATCH /api/links/{id}` 启用或停用 |
| 短链接跳转 | `GET /s/{shortCode}` 访问短链接 |

导入已有项目时选择已有模块，按请求方法和路径匹配接口，并按 tags 分组，避免重复创建模块或接口。本地文档更新不代表已同步到 Apifox 线上项目。

## 当前范围

用户实体 `User` 对应 `app_user` 表，包含登录账号、密码哈希、昵称、状态及创建/更新时间。账号唯一且不区分大小写，状态为 `0`（正常）或 `1`（禁用）。密码哈希不参与 JSON 序列化和实体的 `toString()` 输出。SQL 初始化保持关闭，需要手动执行脚本。

短链接的 `userId`（数据库列 `user_id`）表示创建人，数据库要求非空并建立索引。接入登录前，创建接口按用户名查询正常状态的开发用户 Guts 并关联其 ID；不存在或已禁用时返回 503。可通过 `short-link.development-username` 更改开发用户，接入登录后应改为从登录状态获取当前用户，不接受客户端指定创建人。

开发账号为 `Guts`，初始密码为 `Guts@2026!Init`，昵称为 `Guts`。脚本使用带随机盐的 PBKDF2-HMAC-SHA256 哈希（600000 次迭代），格式为 `pbkdf2_sha256$迭代次数$Base64盐$Base64哈希`。`PasswordUtil.hashPassword(rawPassword)` 生成随机盐及该格式的哈希，`PasswordUtil.verifyPassword(rawPassword, storedHash)` 校验密码，兼容现有初始化数据。当前仅提供密码工具，尚未接入登录。该账号仅用于本地开发。

项目尚未实现登录鉴权、管理页面、访问统计和限流，适合本地开发学习，公开部署前需要进一步完善。

# ShortLink 短链接服务

基于 Spring Boot、MyBatis 和 MySQL 的短链接项目，已实现会话登录认证、创建短链接、按用户隔离的列表查询、启用/停用和公开访问跳转；前端提供登录/退出页面，短链接管理页面待实现。

## 已实现功能

- `POST /api/auth/login`：校验用户名和密码，创建服务端会话（30 分钟空闲失效），通过 `Set-Cookie` 下发 JSESSIONID。
- `GET /api/auth/me`：返回当前登录用户信息，并重新校验数据库用户状态。
- `POST /api/auth/logout`：使当前会话失效，幂等操作。
- `POST /api/links`：需登录；接收 JSON，校验原网址和有效期，生成 7 位 Base62 短码并保存数据库，创建人取当前登录用户（请求体不接收 userId）。
- `GET /api/links`：需登录；仅返回当前登录用户的全部短链接，包含停用和过期记录，按 ID 倒序返回，每条记录包含完整 `shortUrl`；无记录时 `data` 为 `[]`，当前不分页。
- `PATCH /api/links/{id}`：需登录且只能操作自己的记录；传入 `{"enabled":false}` 停用，`{"enabled":true}` 重新启用，返回更新后的完整记录（含 `shortUrl`）。重复设置相同状态仍成功；重新启用不延长有效期；记录不存在或不属于当前用户均返回 404。
- `GET /s/{shortCode}`：公开接口，无需登录；查询映射并返回 302 重定向；不存在、停用、过期分别返回 404、403、410。
- 管理接口和错误响应使用统一的 `Result`；未登录或会话失效返回 HTTP 401 `{"code":0,"msg":"请先登录","data":null}`；重定向成功时通过 `Location` 响应头跳转，没有 JSON 响应体。
- 数据库唯一索引防止短码重复，发生冲突时最多尝试 5 次。

## 本地运行

1. 安装 JDK 17 或以上、Maven 和 MySQL 8.0.16 或以上。
2. 创建 `shortLink` 数据库（名称与 `application.yml` 保持一致），并在该数据库中执行 `src/main/resources/db/schema.sql`。脚本建立短链接表和用户表，并初始化测试用户 `testuser`（密码 `Test@2026!Init`，昵称“测试用户”）；同时保留历史开发账号 `Guts` 的初始化数据。重复执行保留已有账号和已经分配的创建人。
3. 在 `application.yml` 中核对数据库地址及用户名，在启动环境中设置 `DB_PASSWORD`。不要将真实密码提交到仓库。
4. 运行 `ShortLinkApplication`，服务默认监听 `http://localhost:8080`。
5. 启动前端：进入 `frontend` 目录，执行 `npm install` 和 `npm run dev`，访问 `http://localhost:5173`。开发环境 Vite 将 `/api` 代理到 `http://localhost:8080`，axios 请求使用 `withCredentials: true` 携带会话 Cookie。

使用自定义域名时，通过 `short-link.base-url` 配置生成短链接的地址前缀。

登录与创建请求示例：

```http
POST /api/auth/login
Content-Type: application/json

{"username":"testuser","password":"Test@2026!Init"}
```

```http
POST /api/links
Content-Type: application/json
Cookie: JSESSIONID=<登录返回的会话 Cookie>

{"originalUrl":"https://example.com","expiresAt":null}
```

`expiresAt` 可以省略或为 `null`，表示长期有效；非空时格式为 `yyyy-MM-dd HH:mm:ss`，按服务器本地时间解释，必须晚于当前时间。

创建响应包含数据库 `id`，可直接用于启用/停用；所有接口的日期字段统一使用 `yyyy-MM-dd HH:mm:ss`。状态修改的 `id` 必须为正整数，`enabled` 必填且不可为 `null`。参数错误返回 400，未登录返回 401，记录不存在或跨用户访问返回 404，链接停用返回 403，链接过期返回 410。

## 验证

```powershell
mvn test
```

当前 `mvn test`：27 项测试通过，覆盖登录、`/api/auth/me`、退出登录、会话超时、参数校验、短码冲突重试、按用户隔离的列表与状态修改、跨用户 404、状态切换以及跳转行为。完整流程测试通过 H2 内存数据库的 MySQL 兼容模式执行实际 MyBatis SQL；测试使用独立测试账号数据，无需本机 MySQL 或数据库密码。部署前仍需在目标 MySQL 上联调，H2 不等同于 MySQL。

## Apifox 接口文档

`docs/openapi.json` 包含与当前代码对应的请求、响应、模型和示例，可作为 OpenAPI 3 格式导入 Apifox。Apifox ShortLink 项目已于 2026-12-18 同步更新接口、数据模型和项目 Markdown 文档。

| 分类 | 接口 |
| --- | --- |
| 用户认证 | `POST /api/auth/login` 用户登录、`GET /api/auth/me` 获取当前登录用户、`POST /api/auth/logout` 退出登录 |
| 短链接管理 | `POST /api/links` 创建短链接、`GET /api/links` 查看当前用户的短链接、`PATCH /api/links/{id}` 启用或停用 |
| 短链接跳转 | `GET /s/{shortCode}` 访问短链接（公开） |

导入已有项目时选择已有模块，按请求方法和路径匹配接口，并按 tags 分组，避免重复创建模块或接口，以接口详情为准核对路径、响应 ID 和示例。

## 当前范围

用户实体 `User` 对应 `app_user` 表，包含登录账号、密码哈希、昵称、状态及创建/更新时间。账号唯一且不区分大小写，状态为 `0`（正常）或 `1`（禁用）。密码哈希不参与 JSON 序列化和实体的 `toString()` 输出。SQL 初始化保持关闭，需要手动执行脚本。

短链接的 `userId`（数据库列 `user_id`）表示创建人，数据库要求非空并建立索引。创建接口从当前登录会话获取用户 ID，不接受客户端指定创建人；列表和状态修改均按当前登录用户隔离。`ShortLink` 的 `shortUrl` 为响应字段，不写入数据库，列表和状态修改响应会按 `short-link.base-url` 与短码填充完整地址。

测试账号为 `testuser`，初始密码为 `Test@2026!Init`，昵称为“测试用户”；该账号用于本地开发与测试。脚本使用带随机盐的 PBKDF2-HMAC-SHA256 哈希（600000 次迭代），格式为 `pbkdf2_sha256$迭代次数$Base64盐$Base64哈希`。`PasswordUtil.hashPassword(rawPassword)` 生成随机盐及该格式的哈希，`PasswordUtil.verifyPassword(rawPassword, storedHash)` 校验密码，兼容现有初始化数据。该账号仅用于本地开发和测试，不要用于生产环境。

项目尚未实现短链接管理前端页面、访问统计和限流，适合本地开发学习，公开部署前需要进一步完善。

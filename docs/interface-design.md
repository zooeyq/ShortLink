# ShortLink 接口设计与认证更新

更新日期：2026-12-18。对应后端接口、会话认证与前端联调需求；同步更新 Apifox ShortLink 项目中的接口、数据模型和本文档。

## 概览

- 服务地址：http://localhost:8080（本地）。
- 除访问短链接 `GET /s/{shortCode}` 为公开接口外，`/api/links` 下的创建、列表、启用/停用接口均需先登录。
- 成功响应：`{code:1,msg:"success",data:...}`；失败响应：`{code:0,msg:"错误说明",data:null}`。
- 所有日期字段使用 `yyyy-MM-dd HH:mm:ss`，无时区，按服务器本地时间解释。

## 认证与会话

| 功能 | 方法及路径 | 请求与返回 |
| --- | --- | --- |
| 用户登录 | POST /api/auth/login | JSON：username、password 必填；成功返回 id（字符串）、username、nickname，并通过 Set-Cookie 下发 JSESSIONID 会话 Cookie |
| 获取当前用户 | GET /api/auth/me | 需会话 Cookie；返回 id（字符串）、username、nickname |
| 退出登录 | POST /api/auth/logout | 需会话 Cookie；幂等，未登录也返回成功，data 为 null |
| 创建短链接 | POST /api/links | 需登录；JSON：originalUrl 必填，expiresAt 可省略或 null；创建人取当前登录用户；返回 id、shortUrl、shortCode、originalUrl、expiresAt |
| 查看当前用户列表 | GET /api/links | 需登录；仅返回当前登录用户的全部记录（含停用及过期），按 id 倒序，每条记录包含完整 shortUrl；无记录 data 为 [] |
| 启用或停用 | PATCH /api/links/{id} | 需登录且只能操作自己的记录；JSON：enabled 为 true 或 false；返回更新后的完整记录（含 userId 和完整 shortUrl） |
| 访问跳转 | GET /s/{shortCode} | 公开；有效链接返回 302 和 Location，无 JSON 响应体；不存在 404、停用 403、过期 410 |

会话说明：

- 登录成功创建 HttpSession，空闲 30 分钟后失效；重新登录会先使旧会话失效并签发新会话。
- 后续请求需携带 JSESSIONID Cookie。前端 axios 使用 `withCredentials: true`，开发环境 Vite 已将 `/api` 代理到 `http://localhost:8080`。
- 用户不存在、密码错误、账号已停用：登录统一返回 401 `用户名或密码错误`。
- `/api/auth/me` 校验会话并重新查询数据库：用户不存在、ID 不一致或账号已停用会失效会话并返回 401 `登录状态已失效`；无会话返回 401 `请先登录`。
- 当前 `/api/links` 拦截器只检查会话，不在每次请求时实时查询账号停用状态（后续迭代可补齐）。
- `/api/links` 未登录或会话失效时返回 HTTP 401，响应体 `{"code":0,"msg":"请先登录","data":null}`。

测试账号（仅本地/测试库）：`testuser` / `Test@2026!Init`，昵称“测试用户”。测试库与本地开发库均使用该账号作为测试用户；生产环境不要使用。

## 请求与响应约定

创建请求示例：`POST /api/links`，`Content-Type: application/json`，请求体 `{"originalUrl":"https://example.com","expiresAt":null}`。归属用户由登录会话决定，请求体不接收 userId。

状态修改示例：`PATCH /api/links/1`，`Content-Type: application/json`，请求体 `{"enabled":false}`。重新启用传 `{"enabled":true}`。

- 创建：originalUrl 必须为有效 HTTP/HTTPS 地址；请求体中的 userId 不会被接受为归属依据；返回 id 可用于后续状态修改；同一原网址允许重复创建；短码当前为 7 位字母数字，冲突最多重试 5 次。
- 列表：响应记录包含 `id,userId,shortUrl,shortCode,originalUrl,enabled,expiresAt,createdAt,updatedAt`，其中 `shortUrl` 按 `short-link.base-url` 与短码生成；只返回当前用户的数据，不分页。
- 状态修改：id 必须为正整数，enabled 必须为布尔值且不可为 null；只修改 enabled，不修改原网址和有效期；重复设置相同状态成功；记录不存在或不属于当前用户均返回 404 `短链接不存在`；响应返回包含完整 `shortUrl` 的最新记录。
- 跳转：有效时返回 302，Location 为原网址，Cache-Control: no-store；不存在 404、停用 403、过期 410；同时停用且过期优先返回 403；重新启用不会延长有效期。
- 错误状态：参数校验或 JSON/日期格式错误 400；错误凭证或未登录 401；链接停用 403；记录不存在/跨用户访问 404；链接过期 410；不支持的 Content-Type 415；服务器内部错误 500。

## 前端联调状态

- 已实现登录页与登录/退出状态切换（Login.vue、useLogin/auth 状态）。
- 短链接管理页面（创建、列表、启停）尚未实现；后续联调时可复用登录后的会话 Cookie。
- 调试前请确认后端已设置 `DB_PASSWORD` 环境变量并启动；本地数据库脚本中包含测试用户 `testuser`。

## 验证结果

最近一次 `mvn test`：27 项测试通过，0 失败、0 错误。覆盖认证（登录、`/me`、退出、会话属性与超时）、创建参数校验与短码冲突重试、按用户隔离的列表与状态修改、跨用户 404、跳转重定向及 H2 MySQL 兼容模式下的 Mapper SQL 流程。

验证边界：数据库测试使用 H2 MySQL 兼容模式，尚未连接目标 MySQL 验证唯一索引、大小写排序规则和并发行为；部署环境仍需联调。Apifox 接口状态保留为开发中。

## 联调步骤

1. 使用本地开发库 / 测试库账号启动服务（`http://localhost:8080`）。
2. 调用 `POST /api/auth/login`（`testuser` / `Test@2026!Init`），在客户端保存 Set-Cookie 中的 JSESSIONID。
3. 调用 `GET /api/auth/me` 确认返回当前用户；调用 `GET /api/links` 查看当前用户的空列表。
4. 携带 Cookie 调用 `POST /api/links` 创建短链接，记录响应 id 和 shortCode；调用 `GET /api/links` 确认记录包含 userId 且仅为当前用户数据。
5. 不携带 Cookie 访问 `GET /s/{shortCode}`，关闭自动跟随重定向，检查 302、Location 和 Cache-Control: no-store。
6. 携带 Cookie 发送 `enabled:false`，确认列表状态为 false，访问返回 403；发送 `enabled:true`，确认未过期链接恢复 302。
7. 使用另一个账号的 Cookie 访问该记录 id 的 PATCH，确认返回 404；调用 `POST /api/auth/logout` 后访问 `GET /api/links`，确认返回 401。

curl 示例（Windows 下可按需调整引号）：

```bash
curl -c cookie.txt -H "Content-Type: application/json" -d "{\"username\":\"testuser\",\"password\":\"Test@2026!Init\"}" http://localhost:8080/api/auth/login
curl -b cookie.txt http://localhost:8080/api/auth/me
curl -b cookie.txt http://localhost:8080/api/links
curl -b cookie.txt -X POST -H "Content-Type: application/json" -d "{\"originalUrl\":\"https://example.com\",\"expiresAt\":null}" http://localhost:8080/api/links
curl -b cookie.txt -X POST http://localhost:8080/api/auth/logout
```

完整请求、响应模型及示例见同目录 openapi.json；Apifox ShortLink 项目包含对应的 7 个接口（4 个短链接/跳转接口与 3 个认证接口）、数据模型及本文档。

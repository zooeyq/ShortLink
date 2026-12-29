# ShortLink 接口设计与实现

更新日期：2026-12-24。本文档描述当前代码实际提供的接口、数据口径与前端联调方式；完整的请求、响应模型和示例见 [openapi.json](openapi.json)。

## 概览

- 服务地址：`http://localhost:8080`（本地）；前端开发地址为 `http://localhost:5173`。
- **18 条路径、23 个操作**：认证 3、短链接 7、分组 5、回收站 4、分析 3、公开跳转 1。需要登录的接口为 `/api/links/**`、`/api/groups/**`、`/api/recycle-bin/**`、`/api/analytics/**`；`/api/auth/login` 与 `/api/auth/me` 遵循各自的会话约定，公开接口只有 `GET /s/{shortCode}`。
- 成功响应统一为 `{ "code": 1, "msg": "success", "data": ... }`，失败响应为 `{ "code": 0, "msg": "错误说明", "data": null }`。状态码与错误说明一起表达原因，前端可以显示 `msg`。
- 日期时间使用 `yyyy-MM-dd HH:mm:ss`，无时区，以服务器本地时间解释；统计日期使用 `yyyy-MM-dd`。所有写操作的归属来自会话，不从请求体接收 `userId`。

| HTTP 状态 | 典型场景 |
| --- | --- |
| 400 | 参数校验失败、`days` 不在 1–90、分组顺序集合与当前分组不一致、引用了不存在的分组 |
| 401 | 未登录、会话失效、登录失败 |
| 403 | 短链接停用 |
| 404 | 短链接/分组不存在，或属于他人；回收站中不存在目标 |
| 409 | 自定义短码被占用；同一账号下分组重名 |
| 410 | 短链接已过期（即使 `enabled=true`） |
| 429 | 固定窗口限流触发 |
| 500 | 未预期异常，不向客户端泄露堆栈 |

## 认证与会话

| 功能 | 方法及路径 | 请求与返回 |
| --- | --- | --- |
| 用户登录 | `POST /api/auth/login` | JSON：`username`（非空、≤64）、`password`（非空、≤256）；成功返回 `id`（字符串）、`username`、`nickname`，并通过 `Set-Cookie` 下发 `JSESSIONID` |
| 获取当前用户 | `GET /api/auth/me` | 需要会话 Cookie；返回 `id`、`username`、`nickname` |
| 退出登录 | `POST /api/auth/logout` | 幂等；未登录也返回成功，`data` 为 `null` |

会话约定：

- 登录成功创建 `HttpSession`，空闲 30 分钟后失效；重新登录会使旧会话失效并签发新会话。
- 用户不存在、密码错误、账号已停用，登录统一返回 401 `用户名或密码错误`。
- `/api/auth/me` 会重新查询数据库校验用户：用户不存在、ID 不一致或账号已停用会使会话失效并返回 401 `登录状态已失效`；无会话返回 401 `请先登录`。
- 管理接口由 `LoginInterceptor` 校验会话；未登录或会话失效返回 HTTP 401 `{"code":0,"msg":"请先登录","data":null}`。前端 axios 设置 `withCredentials: true`，Vite 将 `/api` 代理到 `http://localhost:8080`。
- 本地测试账号：`testuser` / `Test@2026!Init`，昵称“测试用户”；历史开发账号 `Guts` 保留在初始化脚本中。仅用于本地开发与测试。

## 短链接、批量创建与分组

### 短链接接口

| 功能 | 方法及路径 | 请求与返回 |
| --- | --- | --- |
| 创建短链接 | `POST /api/links` | JSON：`originalUrl` 必填；`customCode`、`expiresAt`、`groupId` 可选。返回 `CreateLinkResponse`：`id, shortUrl, shortCode, originalUrl, expiresAt, groupId` |
| 批量创建 | `POST /api/links/batch` | JSON：`{ "links": [CreateLinkRequest, ...] }`，至少 1 条、最多 100 条，每一项都按单条规则校验。返回 `{createdCount, links}`，顺序与请求一致 |
| 查看当前用户列表 | `GET /api/links` | 当前登录用户全部**未删除**记录（含停用、过期），按 id 倒序；`ShortLink` 含 `id,userId,shortCode,originalUrl,enabled,shortUrl,expiresAt,groupId,groupName,deletedAt,createdAt,updatedAt,clickCount,lastAccessedAt`；无记录为 `[]` |
| 启用或停用 | `PATCH /api/links/{id}` | JSON：`enabled` 必填布尔值；返回更新后的完整 `ShortLink` |
| 移动到分组 | `PATCH /api/links/{id}/group` | JSON：`groupId` 可为正整数或 `null`（未分组）；只能填自己拥有的分组；返回更新后的 `ShortLink` |
| 移入回收站 | `DELETE /api/links/{id}` | 软删除自己的未删除记录，返回 `data:null`；记录进入回收站，访问明细保留，短码立即不可跳转 |
| 访问跳转 | `GET /s/{shortCode}` | 公开；有效时 302 到原网址并带 `Cache-Control: no-store`；不存在/在回收站 404、停用 403、过期 410、触发限流 429 |

### 创建与批量规则

- `originalUrl` 必须是有效 HTTP/HTTPS 地址（`@URL` 与 `(?i)^https?://.*` 校验）；原网址文本原样保存和跳转。
- `customCode` 为 `null` 或省略时由 `ShortCodeUtil` 生成 7 位随机 Base62 短码；自动生成遇到唯一键冲突最多重试 5 次。
- 非空 `customCode` 必须匹配 `^[A-Za-z0-9_-]{3,16}$`；全库唯一、区分大小写。冲突返回 409 `该自定义短码已被占用，请换一个`，不会改写或重试用户指定的值。
- 自定义短码一旦创建，移入回收站期间仍占用该短码（防止旧链接被劫持）；彻底删除后才可以重新使用。
- `expiresAt` 为 `null`/省略时永久有效；非空时必须是未来时间。`groupId` 省略/`null` 为未分组；非空时必须属于当前用户，否则 400 `分组不存在`。校验先于插入，失败不会留下半条链接。
- 创建单条与批量创建都按用户限流。批量接口在服务层是一个 `@Transactional` 操作：任意一条校验、分组归属、短码冲突或数据库异常都会回滚整批（包括自动生成短码的条目），不会留下半成品；失败仍会消耗已计入的限流额度。界面批量表单统一请求随机短码，但接口支持每项自己的 `customCode`、`expiresAt` 和 `groupId`。
- `shortUrl` 由 `short-link.base-url` 去尾斜杠后拼 `/s/{shortCode}`，默认 `http://localhost:8080`，仅适用于本机测试。

### 分组接口与规则

| 功能 | 方法及路径 | 请求与返回 |
| --- | --- | --- |
| 查看分组 | `GET /api/groups` | 当前用户的分组，按 `sort_order, id` 升序；`LinkGroup` = `id,userId,name,sortOrder,linkCount,createdAt,updatedAt`，`linkCount` 只计未删除链接 |
| 新建分组 | `POST /api/groups` | JSON：`{ "name": "..." }`，去首尾空白后 1–32 个字符；返回新分组（含真实 `createdAt`/`updatedAt`） |
| 重命名 | `PATCH /api/groups/{id}` | JSON：`{ "name": "..." }`；返回刷新后的分组 |
| 调整顺序 | `PUT /api/groups/order` | JSON：`{ "groupIds": [1,2,3] }` 必须恰好是当前用户当前全部 ID 的集合，不能缺失、重复或带他人 ID；返回重排后的完整列表 |
| 删除分组 | `DELETE /api/groups/{id}` | 返回 `data:null`；只删除分组，把该用户**包括回收站**在内的组内链接全部移到未分组，不删除链接与访问记录 |

- 分组名按用户唯一（数据库唯一键 + 服务端捕获 `DuplicateKeyException`），重复返回 409 `已有同名分组，请换一个名字`；不存在或属于他人的分组统一 404 `分组不存在`。
- 新分组追加到末尾，`sortOrder` 为当前最大值 + 1（第一条为 0）。重排遇到列表已变化或不完整时返回 400 `分组列表已变化，请刷新后重试`，前端需要重新加载分组再试。
- 删除分组时先清理链接引用再删行，两步在同一事务中；旧版本只有一个分组时也按相同流程处理。

## 链接备注

单条创建可选传 `remark`，例如 `{"originalUrl":"https://example.com","remark":"公众号推广"}`。每条短链独立保存备注。管理端创建、列表及返回最新链接记录的接口均返回 `remark`（字符串或 `null`）。

`PATCH /api/links/{id}/remark` 更新当前账号的未删除链接。例如提交 `{"remark":"客户问卷"}`，成功后 `data` 返回完整链接记录。提交 `{"remark":null}` 或空白字符串可清空。去除首尾空白后限制 100 个 Unicode 码点，缺失字段、类型错误或超长返回 400，未登录返回 401，目标不存在、已回收或属于其他账号时返回 404。回收和恢复保留备注。

现有库在启动新版本前执行 `src/main/resources/db/schema.sql`，检查 `short_link.remark` 为 `VARCHAR(100) NULL`。旧记录保留空值。应用回退时保留新列及备注数据。

## 回收站

| 功能 | 方法及路径 | 说明 |
| --- | --- | --- |
| 查看回收站 | `GET /api/recycle-bin?keyword=...` | 当前用户所有带 `deletedAt` 的链接（含 `shortUrl`、`groupId`、`groupName`、`clickCount`），按删除时间倒序；`keyword` 可选，服务端对短码、原网址、备注、分组名忽略大小写包含匹配；前端也会即时过滤 |
| 恢复 | `POST /api/recycle-bin/{id}/restore` | 清空 `deletedAt` 并重新加入 Bloom/缓存，返回恢复后的 `ShortLink`；是否启用、是否过期、原过期时间及分组保持删除前状态 |
| 彻底删除一条 | `DELETE /api/recycle-bin/{id}` | 只允许删除自己在回收站中的记录；物理删除 `short_link`，外键级联删除其 `link_access_log`，并使短码缓存失效 |
| 清空回收站 | `DELETE /api/recycle-bin` | 单事务删除当前用户所有已删除链接，返回物理删除条数（整数）；逐条使短码缓存失效 |

- 回收站列表搜索只查已删除链接，普通 `GET /api/links` 永不返回它们；恢复/彻底删除不存在或他人目标返回 404 `回收站中不存在这条短链接`。对未删除链接调用彻底删除也返回 404，不能绕过回收站。
- `GET /s/{shortCode}` 查不到在回收站中的链接，统一 404 `短链接不存在`。恢复后再次生效：原先停用仍 403，已过期仍 410。
- 彻底删除前可先给用户显示短码、原网址、删除时间、历史点击；`DELETE` 的恢复/彻底删除均有业务状态码，前端进行中禁用按钮防止重复提交。
- `link_group` 删除或链接移入回收站后 `group_id` 可能为 `null`，查询通过 `LEFT JOIN` 得到可选 `groupName`。没有为 `group_id` 建外键，因为它允许未分组且删除分组要保留链接。

## 跳转、点击缓冲与访客识别

### 跳转顺序

1. 进入 `/s/{shortCode}` 先按客户端 IP 限流（默认 3000 次/分钟），再解析短码。
2. 短码查询只匹配 `deleted_at IS NULL` 的记录；启用时先用 Redis 缓存/Bloom，异常后降级为进程内缓存与数据库。不存在 → 404 `短链接不存在`。
3. 状态顺序：不存在/在回收站 404；`enabled=false` → 403 `短链接已停用`；`expiresAt != null && !expiresAt.isAfter(now)` → 410 `短链接已过期`。同时停用且过期优先 403。
4. 有效：整理旁路访问事件（即使解析或入队失败也只记警告，不阻止 302），然后返回 `302 Found` + `Location: 原网址` + `Cache-Control: no-store`。

### 点击事件

- `RedirectController` 收集 `Referer`、`User-Agent`（各截断至 512 字符）、匿名访客哈希、时间、原始 IP 派生的限流键等；`UserAgentParser` 生成粗粒度 `device`（桌面/手机/平板/其他/未知）、`browser`（Edge/Opera/Firefox/Chrome/Safari/curl/Postman/其他/未知）、`os`（iOS/Android/Windows/macOS/ChromeOS/Linux/未知）和 `source`（Referer 主机名小写、无 Referer 为 `直接访问`、非法 Referer 为 `其他来源`）。
- `ClickEventBuffer` 是旁路异步写入：请求线程只入有界队列（默认容量 50000），Spring 定时任务默认每 200ms 抽一批最多 500 条批量插入 `link_access_log`；跳转不等待落库。队列满时丢弃事件并计数，不阻塞跳转；关闭时最多等待 `shutdown-timeout-ms`（默认 5000）冲刷队列。
- 批插入若因链接被彻底删除违反外键，会退化为逐条插入并仅丢弃失效事件，避免“毒丸”阻塞整批及其他链接；其他瞬时数据库异常会重新入队等待下轮重试。`short-link.click-buffer.enabled=false` 时走同步写入路径（若批量 mapper 不可用则回退单条插入）。
- `clickCount`、`lastAccessedAt` 由 `link_access_log` 聚合而来；同一次访客重复打开会重复计数；在缓冲尚未落库的短暂窗口内，列表与统计可能暂时滞后。真正有效跳转才记录事件（404/403/410 不记）。

### 访客标识与来源

- 访客哈希 = `SHA-256(进程随机 32 字节盐 | 自然日 | 客户端 IP | User-Agent)`，以 64 位十六进制存 `visitor_hash`。不设访客 Cookie，**原始 IP 与完整 User-Agent 不写入 `link_access_log`**（原始 UA 仅作为入队事件在内存中短暂存在，落库的是解析分类与匿名哈希；原始 Referer 文本会存 512 字符以便展示）。
- 盐在 `VisitorIdentity` 构造时随机生成，进程重启后同一天的哈希会变化，因此 `uniqueVisitors` 是进程内按日近似值，不是跨重启的稳定身份。独立访客为所选日期窗口内同一链接（或全部链接）的 `COUNT(DISTINCT visitor_hash)`；跨天同一访客不计为同一人。
- 默认只信任本机回环代理传入的 `X-Forwarded-For` 首项；其他直连请求使用 `remoteAddr`，因此放在可信反向代理后需正确设置该头。日志不存储原始 IP；限流和访客哈希需要它时只在内存中处理。
- 来源按 Referer 的主机名粗分，不区分路径、不做 UTM/搜索引擎分类。设备/浏览器/系统分类是轻量字符串规则，未知 UA 归到“未知”，爬虫工具 UA 归设备“其他”。

## 访问分析

3 个接口都需要登录，且只统计当前用户自己的未删除短链接；`days` 默认 7，必须是 1–90 的整数（否则 400 `统计天数需在 1–90 之间`）。`linkId`/路径 `id` 必须是当前用户的正整数 ID。

| 功能 | 方法及路径 | 返回数据 |
| --- | --- | --- |
| 分析汇总 | `GET /api/analytics/overview?days=7` | `totalLinks, activeLinks, totalClicks, clicksInRange, daily[{date,clicks}]` |
| 单链接分析 | `GET /api/analytics/links/{id}?days=7` | `linkId, totalClicks, clicksInRange, daily`；他人/不存在/已移入回收站返回 404 |
| 访客画像 | `GET /api/analytics/insights?days=7&linkId=` | `clicksInRange, uniqueVisitors, browsers[], operatingSystems[], devices[], sources[], recentVisits[]`；`linkId` 省略为全部未删除链接，传入时同上校验归属 |

数据口径：

- `totalLinks`：当前用户未删除短链接总数（含停用、过期、未分组）。`activeLinks`：`enabled=true` 且 `expiresAt == null || expiresAt > now`，按请求时实时判断。
- `totalClicks`：所有未删除链接的累计有效跳转（聚合 `link_access_log`）；`clicksInRange`：所选窗口内的点击合计，等于 `daily` 各天之和；`uniqueVisitors`：窗口内去重访客数，不保证等于点击。
- `daily`：按日期升序、无缺口，长度始终等于 `days`。窗口从服务器今天向前推 `days - 1` 天到今天的本地日期（`accessed_at >= startDate 00:00:00`），零点击日期补 0。停用/过期期间的访问记录只要属于未删除链接仍计入历史区间；彻底删除链接连同记录删除，因此不再计入。
- `browsers/operatingSystems/devices/sources` 每项为 `{label, clicks}`：按分类聚合区间内的点击数，降序，可能包含“未知”“其他”“直接访问”“其他来源”或主机名；最多取决于数据分布（SQL 输出全部实际分类）。`recentVisits` 是区间内最新 20 条（不按链接删除与否独立改变），字段 `linkId, shortCode, shortUrl, originalUrl, referrer, device, browser, os, source, accessedAt`，其中 URL 与时间可直接展示；来源按主机显示，不输出原始 IP 或哈希。
- 前端分析页选 7/30/90 天时分别请求汇总、访客画像和单条详情（选中链接时）。每日柱形固定按日期升序；今天用强调色，其他天用深松绿；无点击时仍展示空状态提示与可展开的完整日期表。每个柱形带原生 `title` 提示（可查看该日日期与次数），完整数据可直接展开每日数据表。排行按累计点击降序；选中排行中的一条后调用单链接分析/画像，详情显示该窗口的点击而非累计。更细的 IP、小时、周几、地区、运营商与分页访问明细不在当前接口范围。
- 单链接分析不使用请求传入的 `userId`；越权 id 统一 404，避免泄露其他账号是否存在该记录。所有日期窗口以服务器 `LocalDate.now()` 为准，浏览器时区与服务器不一致时以服务器为准。

## 数据结构

- `app_user`：`id, username, password_hash, nickname, status, created_at, updated_at`。账号唯一且不区分大小写；状态 0 正常、1 禁用。密码为带随机盐的 PBKDF2-HMAC-SHA256，600000 次迭代，不参与 JSON 输出。
- `short_link`：`id, user_id, short_code, original_url, enabled, expires_at, created_at, updated_at`，第二版追加 `group_id`（可空，未分组）、`deleted_at`（可空，回收站），并增加 `(user_id, deleted_at, id)` 索引。`short_code` 为 ASCII 且用 `ascii_bin` 区分大小写排序规则，全表唯一；`(user_id)` 建索引。未对 `user_id`/`group_id` 建物理外键，业务归属由 SQL 的 `user_id` 条件与校验保证。
- `link_group`：`id, user_id, name, sort_order, created_at, updated_at`；唯一键 `(user_id, name)`，查询索引 `(user_id, sort_order, id)`。
- `link_access_log`：`id, link_id, accessed_at, referrer, user_agent`，第二版追加 `visitor_hash`（ascii 64）、`device, browser, os, source` 文本分类；索引 `(link_id, accessed_at)` 与 `(link_id, visitor_hash, accessed_at)`；外键 `link_id → short_link.id ON DELETE CASCADE`。
- SQL 初始化脚本位于 `src/main/resources/db/schema.sql`，可重复执行以创建缺失表和原地补字段/索引；会保留已有账号、链接和访问记录。旧库升级时已有链接自动落入未分组、非回收站、无画像的事件保持原样；应用不自动执行 SQL，部署时需要手动执行。

## 缓存、布隆过滤器与限流

- 配置前缀在 `application.yml`：`short-link.cache.enabled/prefix/redis-ttl/redis-ttl-jitter/local-max-size/local-ttl/recovery-interval/bloom-key/bloom-bits/bloom-hash-count`，`click-buffer.*`，`rate-limit.enabled/window-seconds/redirect-limit/create-limit/batch-limit`；环境变量可覆盖主要开关与阈值（见 README）。
- 短码缓存键 `sl:link:{shortCode}`，值由 `LinkCacheService` 编解码；Bloom 键 `sl:bloom:short-codes:v1`，8,388,608 bit、7 个哈希。启动时不再用 `KEYS` 做全量清理，缓存按需回填；每次缓存写入都设置基础 TTL（默认 30 分钟）加随机抖动（默认 0～5 分钟），降低大量键同时过期和内存占用。清理均使用渐进式 `SCAN`。创建/恢复后更新 Bloom 并写缓存（降级期间也补充 Bloom，避免恢复后误判不存在）；状态修改、软删除、彻底删除、清空回收站后失效缓存（事务提交后执行）。Bloom 不删除，只会误放行到数据库查询，不会漏掉已缓存新键。
- Redis 缓存正常时只读写共享缓存，不在本地积累副本。Redis 异常后缓存降级到 Caffeine 进程内缓存（默认最多 10,000 条、写入后 30 秒过期），不会无限增长；降级期间单实例仍可提供短码解析，但多实例之间不共享缓存，本地副本只在该实例内可见，TTL 和恢复流程负责收敛一致性。距上次故障至少间隔 `recovery-interval`（默认 5 秒）后只允许一个线程探测恢复：先通过 `SCAN` 清掉本前缀下的共享旧值并丢弃本地副本，成功后自动切回 Redis，失败则继续降级并重新冷却。恢复不依赖重启；若探测清除失败，不会恢复共享缓存。限流与 Bloom 的 Redis 异常仍分别降级到进程内计数和 fail-open 查数据库，不在缓存自动恢复流程内。
- 限流是固定时间窗口（默认 60 秒，Redis 以 `INCRBY` + 首次 `PEXPIRE` 的 Lua 原子执行；键 `sl:rate:{bucket}:{windowEpoch}`）：公开跳转按客户端 IP（3000/分钟），单条创建按登录用户（120/分钟），批量创建按本次条数消耗额度（100/分钟，例如 7 条计 7；与单次最多 100 条的业务上限一致）。超限返回 429 `操作太频繁，请稍后再试`；阈值 <=0 相当于关闭该类限流；`enabled=false` 关闭全部。批量事务失败不退还已消耗额度。Redis 键过期时长 `windowMs+1000`。
- Redis 缓存和限流键可能被共享给多个应用实例；当前 `visitor_hash` 盐仅在单实例内存中，多实例会得到不同访客身份，不承诺跨实例的 UV 一致性。

## 前端联调状态

- 前端为 Vue 3 + TypeScript + Vite 单页应用，无额外路由/状态库；用 URL hash 切换四个工作区视图：`#/links`（默认）、`#/groups`、`#/recycle`、`#/analytics`，未知值回到短链接。
- `api/request.ts` 统一设置 `/api` 前缀和 `withCredentials`、解包统一响应、对后端业务错误优先显示 `msg`，并支持 AbortController 取消旧请求；`api/links.ts`、`api/groups.ts`、`api/recycle.ts`、`api/analytics.ts` 再逐字段校验响应类型。
- `useLinks` 管理单条创建、批量创建结果、列表、搜索/状态/分组过滤、启停、移动、移入回收站；当前用户全量加载，所有筛选在本地进行。`useGroups` 管理分组列表、重命名、排序、删除并在变更后刷新；`useRecycleBin` 管理回收站查询、恢复、彻底删除和清空；`useAnalytics` 管理汇总、7/30/90 天趋势、单链接详情和画像。
- 创建表单 `customCode` 留空时不发送该字段；日期按本地时间转为 `yyyy-MM-dd HH:mm:ss`。新链接插入本地列表顶部；在新建表单输入会清除上一次成功结果；失败保留输入、状态与确认对话框；进行中禁用提交与危险操作；收到 401 会清理当前用户数据并回登录页。
- 可见导航与键盘可用：桌面侧栏 4 个入口（短链接、分组、回收站、访问分析），≤900px 为顶栏简化品牌 + 退出与底部四项导航；表格宽度不足时改记录卡；所有图标按钮有可读 `aria-label`；图片/图标纯装饰不替代文字状态；状态除颜色外都有文字。
- 关键触控目标 ≥44px：链接卡片的复制/移动/启停/删除、概览/详情/关闭按钮、移动端弹窗按钮与选择器、分组操作、回收站按钮、访客画像的链接。`prefers-reduced-motion` 下关闭过渡动画；焦点使用可见 outline，不被卡片圆角裁切。
- 端到端与响应式验收通过 Chrome DevTools Protocol 在真实浏览器运行；脚本只在本机 `.tools/` 中，不参与构建或部署。当前数据库已清理为 41 条原有链接、0 个分组、0 条访问记录；验收没有留下测试分组、链接或点击。

## 验证结果

- 后端：`mvn test` **39 项测试通过，0 失败、0 错误、0 跳过**（10 个测试类）；覆盖认证会话、参数校验、随机短码与自定义后缀冲突/跨用户隔离、启停、单条/批量创建原子性、分组 CRUD/排序/联动、回收站软删/恢复/彻底删除/缓存联动、跳转状态码、点击缓冲与坏事件隔离、分析汇总/单链接/窗口/访客画像 SQL。测试使用 H2 的 MySQL 兼容模式跑真实 MyBatis SQL，不依赖本机 MySQL/Redis。
- 前端：`vue-tsc -b && vite build` 通过，113 个模块，无类型错误；打包产物在 `frontend/dist`（仅开发服务器使用 `frontend/dist` 时不替代后端）。
- 真实 MySQL 8 + Spring Boot + Vite + Redis 浏览器验收：登录与会话恢复；单条创建（含自定义短码、`groupId`）、批量创建 3 条并展示结果、分组创建/重命名/排序/删除联动/按分组筛选、移动链接、启停、搜索/状态筛选、软删除/恢复/彻底删除/清空、跳转 404/302、缓存联动、访问计数与 7/30/90 天分析、单链接详情、访客画像（浏览器/系统/设备/来源/最近访问）、空态与二次确认弹窗；1440/1366/1321/1320/1024/768/390/360px 验证无横向溢出，390px 可操作目标与弹窗适配。验收数据与临时进程记录均已清理，本次改动未修改原有 41 条链接的数据。
- 未覆盖/已知限制：未实现修改原网址或到期时间；无独立访问明细分页/导出、按小时/星期/地区/运营商分析；无团队空间、用户注册、权限角色、链接密码、CSRF 专用令牌、登录防爆破/验证码、分布式限流、多实例 UV 共享、消息队列或生产密钥管理。公开部署前应配置 HTTPS、Cookie `Secure`/`SameSite`、反向代理的可信 `X-Forwarded-For`、登录保护及对 Redis/MySQL 的持久化、备份和容量评估。H2 不等同于目标 MySQL，生产前需在目标数据库做联调。

## 联调快速步骤

1. 创建 `shortLink` 数据库并执行 `src/main/resources/db/schema.sql`，在启动环境中设置 `DB_PASSWORD`；启动本地 Redis（默认 `localhost:6379`）。启动后端 `http://localhost:8080`，在 `frontend` 目录执行 `npm install`、`npm run dev`，访问 `http://localhost:5173`。
2. 使用 `testuser / Test@2026!Init` 登录；在「分组」创建两三个分组，在「短链接」用自定义后缀、到期时间或分组创建单条链接，再试一次「批量生成」。
3. 在列表复制短链、移动分组、启用/停用、搜索与按状态/分组筛选；移入回收站后访问短码应 404，从回收站恢复后再访问应 302；停用 403、过期 410、触发限流 429。在「访问分析」切换 7/30/90 天并点排行中的一条查看详情、访客画像与最近访问。
4. 彻底删除后确认记录与访问明细级联清除、短码可重新创建；用另一个账号调用分组/移动/回收站/分析接口确认均不影响当前用户的数据（404 或列表中不可见）。
5. 观察 `GET /api/analytics/overview?days=7` 的 `daily.length === days`；断言 `clicksInRange === sum(daily.clicks)`、`uniqueVisitors <= clicksInRange`、`totalClicks` 为所有未删除链接累计、`activeLinks` 随停用/过期实时变化。

```bash
curl -c cookie.txt -H "Content-Type: application/json" \
  -d '{"username":"testuser","password":"Test@2026!Init"}' http://localhost:8080/api/auth/login
curl -b cookie.txt -H "Content-Type: application/json" \
  -d '{"originalUrl":"https://example.com/guide","customCode":"guide","expiresAt":null,"groupId":null}' http://localhost:8080/api/links
curl -b cookie.txt "http://localhost:8080/api/analytics/overview?days=7"
curl -b cookie.txt "http://localhost:8080/api/analytics/insights?days=7"
curl -i http://localhost:8080/s/guide
```

Windows PowerShell 自带的 `curl.exe` 可直接运行上述命令；若使用 PowerShell 的 `Invoke-WebRequest`，需要自行处理 `WebRequestSession` 的 Cookie、错误响应和 JSON 编码。

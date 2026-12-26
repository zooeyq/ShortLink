# ShortLink 短链接工作台

一个基于 Spring Boot、MyBatis、MySQL、Redis 与 Vue 3 的个人短链接工作台：把长网址收成容易分享的短链，用分组整理，批量创建，误删后从回收站找回，再回来查看每次访问的趋势和访客画像。

![ShortLink 登录页](docs/screenshots/login.png)

| 短链接工作台 | 访问分析 |
| --- | --- |
| ![短链接工作台](docs/screenshots/links.png) | ![访问分析](docs/screenshots/analytics.png) |
| ![分组管理](docs/screenshots/groups.png) | ![回收站](docs/screenshots/recycle.png) |

> 截图来自本地验收，使用临时验收数据和点击记录，验收后已清理。应用自身不会预置虚构的点击量。

> **在线实例**：已部署到东京服务器 <https://198.13.62.211.sslip.io>，使用 HTTPS、Nginx、systemd、MySQL 与 Redis。部署架构、运维命令、验证结果与注意事项见[东京服务器部署](docs/deployment.md)。

## 功能

- **自动或自定义短码**：留空时生成 7 位随机 Base62 短码；也可以填写 3–16 位字母、数字、下划线或连字符作为自定义后缀。自动短码冲突会重试，自定义短码冲突会明确提示且不改写输入。
- **个人链接管理**：登录后只看得到自己的链接。支持搜索短码或原网址、按全部/启用中/已停用/已过期筛选、按分组筛选、一键复制（禁止剪贴板时显示手动复制）、修改启用状态、移动到分组和移入回收站。
- **有效期与状态**：创建时可指定到期时间，留空为永久有效；状态区分“已停用”和“已过期”。重新启用不会延长有效期。
- **分组管理**：最多 32 个字符的分组名，同一账号下不可重名。支持新建、重命名、上下调整顺序、删除；删除分组只把链接移回未分组，不删除链接。创建单条、批量创建和移动链接时都可以选择分组。
- **批量创建**：一次粘贴最多 100 条原网址，可统一指定分组与到期时间。批量创建在一个数据库事务中完成，任意一条失败会整批回滚，不会留下半成品。
- **回收站**：删除链接先进入回收站，短码立刻停止跳转，但访问记录仍保留；可以恢复，也可以逐条或一键彻底删除。彻底删除后短码才可重新使用；清空回收站前需要二次确认。
- **访问记录与分析**：每次有效跳转异步入队，异步写入时间、来源、User-Agent 解析结果和匿名访客标识。列表展示累计点击与最近访问；分析页提供 7 / 30 / 90 天汇总、每日点击趋势、链接表现排行、选中链接详情，以及访客画像：估算独立访客、人均访问、浏览器/系统/设备/来源分布和最近 20 条访问记录。
- **缓存与限流**：短码解析使用 Redis 缓存和布隆过滤器预筛，创建、更新、移入回收站、恢复或彻底删除后缓存失效；Redis 写入带 TTL 与随机抖动。Redis 异常时降级为有容量上限、会过期的 Caffeine 本地缓存，冷却后自动探测恢复并在恢复前清理过期共享缓存。默认对公开跳转按 IP 限 3000 次/分钟、单用户创建 120 次/分钟、批量创建按条数消耗 100 次/分钟的额度（可在配置中调整或关闭）。
- **完整的页面状态**：登录恢复、表单校验、进行中、成功提示、错误提示、空列表、首次加载骨架、404/跨用户保护、会话失效回到登录页；桌面为侧栏与表格，390 / 360px 手机宽度为顶栏、底栏四项导航和记录卡，关键触控控件至少 44px。
- **会话与归属**：基于服务端 `HttpSession` 的 Cookie 登录，空闲 30 分钟失效；管理接口均重新校验会话用户。链接、分组、回收站、统计与状态修改都按登录用户隔离。

## 技术栈

- 后端：Java 17、Spring Boot 4.1.1、MyBatis Spring Boot Starter 4.0.0、MySQL 8、Spring Data Redis、Jakarta Bean Validation；测试使用 H2 的 MySQL 兼容模式。
- 前端：Vue 3.5、TypeScript 6、Vite 8、Axios；没有额外的路由或状态管理依赖。
- 文档：`docs/openapi.json`（OpenAPI 3.0.3）、`docs/interface-design.md`（接口与实现说明）、`PRODUCT.md`（产品与界面约束）。

## 接口一览

认证共 3 个操作：`POST /api/auth/login`、`GET /api/auth/me`、`POST /api/auth/logout`。

| 模块 | 方法 | 路径 | 说明 |
| --- | --- | --- | --- |
| 短链接管理 | POST | `/api/links` | 创建单条链接，可带 `customCode`、`expiresAt` 与 `groupId` |
| 短链接管理 | POST | `/api/links/batch` | 批量创建 1–100 条，单事务；请求体为 `{ links: [...] }` |
| 短链接管理 | GET | `/api/links` | 当前用户未删除的全部链接，含分组、点击次数和最近访问 |
| 短链接管理 | PATCH | `/api/links/{id}` | 启用或停用当前用户自己的链接 |
| 短链接管理 | PATCH | `/api/links/{id}/group` | 移动链接到自己拥有的分组，`groupId: null` 表示未分组 |
| 短链接管理 | DELETE | `/api/links/{id}` | 移入回收站（软删除），不是立即物理删除 |
| 分组管理 | GET / POST | `/api/groups` | 查看 / 新建当前用户的分组 |
| 分组管理 | PATCH / DELETE | `/api/groups/{id}` | 重命名 / 删除分组；删除分组后组内链接保留并移到未分组 |
| 分组管理 | PUT | `/api/groups/order` | 按完整的 `groupIds` 数组调整分组顺序 |
| 回收站 | GET / DELETE | `/api/recycle-bin` | 查看回收站（可选 `keyword`）/ 清空并返回删除条数 |
| 回收站 | POST | `/api/recycle-bin/{id}/restore` | 恢复短链接并重新加入缓存 |
| 回收站 | DELETE | `/api/recycle-bin/{id}` | 彻底删除一条回收站链接及其访问记录 |
| 访问分析 | GET | `/api/analytics/overview?days=7` | 链接总数、可用数、累计点击、区间点击与每日趋势 |
| 访问分析 | GET | `/api/analytics/links/{id}?days=7` | 单条链接的累计与每日点击，只能查自己未删除的链接 |
| 访问分析 | GET | `/api/analytics/insights?days=7&linkId=` | 估算独立访客、浏览器/系统/设备/来源分布及最近访问 |
| 短链接跳转 | GET | `/s/{shortCode}` | 公开访问；有效返回 302，不存在或在回收站 404、停用 403、过期 410 |

所有管理接口的日期使用 `yyyy-MM-dd HH:mm:ss`，无时区，按服务器本地时间解释；分析接口的 `daily[].date` 使用 `yyyy-MM-dd`。统一响应为 `{code,msg,data}`，未登录/会话失效返回 HTTP 401。完整参数、响应、示例和错误码见 [OpenAPI 文档](docs/openapi.json) 与 [接口设计说明](docs/interface-design.md)。

## 本地运行

前置环境：JDK 17 或以上、Maven 3.9+、MySQL 8.0.16+、Redis（推荐 5+）、Node.js 22+（或满足 Vite 8 要求的 20.19+）。当前开发环境为 Java 21、Maven 3.9、MySQL 8、Redis 5、Node 24。

### Windows 一键启动

不想打开 IDEA 时，直接双击项目根目录的 [start-shortlink.cmd](start-shortlink.cmd)，或者在命令提示符中运行：

```bat
start-shortlink.cmd
```

脚本会检查 Java、Node.js、npm 和 Maven Wrapper，缺少前端依赖时先执行 `npm install`；随后分别打开后端和前端窗口，等待 `8080`、`5173` 端口就绪并打开浏览器。看到“ShortLink 已启动”后，启动器窗口可以关闭；需要停止项目时，关闭 `ShortLink Backend` 和 `ShortLink Frontend` 两个窗口即可。

脚本不会保存数据库密码：优先读取环境变量 `DB_PASSWORD`，否则尝试读取本机 `.idea\workspace.xml` 中已有的运行配置，仍然找不到时才会要求输入。若 MySQL、Redis 未运行，脚本会先尝试启动 `MySQL80`、`Redis` 服务；Redis 服务启动失败时回退到 PATH 中的 `redis-server.exe`。只启动不打开浏览器可运行 `start-shortlink.cmd --no-browser`。

1. 创建本地数据库 `shortLink`，在目标数据库中执行 [schema.sql](src/main/resources/db/schema.sql)。脚本会创建 `app_user`、`short_link`、`link_group`、`link_access_log`，并初始化测试账号 `testuser`（密码 `Test@2026!Init`、昵称“测试用户”）以及历史账号 `Guts`。重复执行会保留已有账号、链接和访问记录；旧版数据库可通过同一脚本补齐分组、软删除和访客画像字段及索引。
2. 启动本地 Redis（默认 `localhost:6379`，当前配置未启用密码）。可用下面的命令确认：

   ```powershell
   redis-server
   redis-cli ping   # 应返回 PONG
   ```

   默认配置把短码缓存键放在 `sl:link:`、布隆过滤器放在 `sl:bloom:short-codes:v1`，限流键放在 `sl:rate:`。Redis 不可用时，短码缓存会降级到带容量上限和过期时间的进程内缓存并定时探测恢复，限流会降级到进程内计数；降级期间无法保证多实例缓存一致，要获得完整的多实例语义，应确保 Redis 可用。
3. 核对 `src/main/resources/application.yml` 的数据库地址和用户名（默认 `jdbc:mysql://localhost:3306/shortLink`、`root`），在启动环境中设置 `DB_PASSWORD`，不要把真实密码写进仓库。
4. 启动后端：

   ```powershell
   $env:DB_PASSWORD = "你的本地数据库密码"
   mvn spring-boot:run
   ```

   默认地址 `http://localhost:8080`。也可以用 `mvn -DskipTests package` 打包后运行 `java -jar target\ShortLink-0.0.1-SNAPSHOT.jar`，或在 IDEA 中配置 `DB_PASSWORD` 后运行 `ShortLinkApplication`。主要可配置项见下表：

   | 环境变量 | 默认值 | 说明 |
   | --- | --- | --- |
   | `DB_PASSWORD` | 无（必填） | 本地 MySQL `root` 密码 |
   | `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis 地址 |
   | `SHORT_LINK_BASE_URL` | `http://localhost:8080` | 生成 `shortUrl` 的公开前缀 |
    | `SHORT_LINK_CACHE_ENABLED` | `true` | 是否启用 Redis 短码缓存 |
    | `SHORT_LINK_CACHE_REDIS_TTL` | `30m` | Redis 短码缓存基础 TTL |
    | `SHORT_LINK_CACHE_REDIS_TTL_JITTER` | `5m` | Redis 缓存 TTL 随机抖动上限（最终 TTL 为基础值加 0 到该值） |
    | `SHORT_LINK_CACHE_LOCAL_MAX_SIZE` | `10000` | Redis 异常时 Caffeine 本地降级缓存的最大条目数 |
    | `SHORT_LINK_CACHE_LOCAL_TTL` | `30s` | 本地降级缓存的写入过期时间 |
    | `SHORT_LINK_CACHE_RECOVERY_INTERVAL` | `5s` | Redis 恢复探测的最短间隔 |
   | `SHORT_LINK_CLICK_BUFFER_ENABLED` | `true` | 是否启用点击事件异步批量写入 |
   | `SHORT_LINK_RATE_LIMIT_ENABLED` | `true` | 是否启用固定窗口限流 |
   | `SHORT_LINK_REDIRECT_LIMIT` | `3000` | 每 IP 每分钟公开跳转上限 |
   | `SHORT_LINK_CREATE_LIMIT` | `120` | 每用户每分钟单条创建上限 |
    | `SHORT_LINK_BATCH_LIMIT` | `100` | 每用户每分钟批量创建额度（按本次条数消耗，与单次最多 100 条的业务上限一致） |

5. 启动前端：

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

   打开 `http://localhost:5173`。开发服务器只把 `/api` 代理到 `http://localhost:8080`，短链跳转地址由后端返回，不受代理影响。
6. 使用 `testuser` / `Test@2026!Init` 登录。若要让别人访问生成的短链，通过 `short-link.base-url` 或 `SHORT_LINK_BASE_URL` 指定访客实际可访问的地址前缀（默认只适合本机）。

## 东京服务器部署

当前公网入口为 <https://198.13.62.211.sslip.io>。2026-12-24 在东京 1 vCPU / 1 GiB 的 Ubuntu 24.04 主机上完成真实部署与公网验收，组件版本为 OpenJDK 21、Nginx 1.24、MySQL 8.0.46、Redis 7.0.15。

- 前端构建产物由 Nginx 提供；`/api/` 与 `/s/` 反向代理到仅监听 `127.0.0.1:8080` 的后端。MySQL 与 Redis 仅监听回环。
- 后端 `shortlink.service` 以独立的 `shortlink` 用户运行，JVM 堆限制为 320 MiB，开机自启；服务器使用 200 MiB 以上 Swap 应对 1 GiB 内存波动。
- Certbot 管理 `198.13.62.211.sslip.io` 的证书、HTTP→HTTPS 跳转和续期定时器，模拟续期通过。
- 生产实例的两个账号密码已轮换为随机强密码，仓库中的初始化密码只用于本地；HTTPS 下 Session Cookie 带 `Secure`、`HttpOnly`、`SameSite=Lax`。
- 公网验收覆盖登录、创建自定义短码、真实跳转 302、点击统计与访客画像、服务重启后数据持久化；验收链接和访问记录已清理。

配置、文件位置、备份、升级与回滚步骤详见[东京服务器部署](docs/deployment.md)。服务器上未配置持续监控或云端防火墙；`sslip.io` 是临时域名，后续可换成自有域名。

## 使用说明

1. 登录后默认进入「短链接」页。粘贴 HTTP/HTTPS 原网址，可选填自定义后缀、到期时间和分组，点击「生成短链」；成功后该链接上方显示带复制按钮的结果，新记录排在表格/卡片首位。
2. 点击「批量生成」可整行粘贴多个网址，统一选择分组和到期时间。界面的「批量生成」使用随机短码；接口层的批量请求同样支持每条自带 `customCode`、`expiresAt` 与 `groupId`，但失败时整批回滚。
3. 「分组」页可新建、重命名、调整顺序、删除分组，并直接查看某组的链接；删除分组只解除归属。链接列表可按状态、分组、关键字联合筛选；每条记录可复制、移动分组、启停或移入回收站。
4. 删除会软删除到「回收站」。回收站里可以恢复或彻底删除；「清空回收站」会清空当前用户全部已删除链接。删除分组不会删除组内任何链接，只解除归属。
5. 「访问分析」页的概览卡片分别显示所选时间范围点击、所有未删除链接累计点击、链接总数（含停用和过期）与当前可用数（启用且未到期）。每天的柱形按服务器本地日期统计；无点击时显示空状态说明，仍可展开每日数据表。选择排行中的链接后，可以查看所选窗口内单独趋势及该链接的访客画像；访客画像也支持切换时间范围。
6. 刷新页面会尝试通过 `/api/auth/me` 恢复会话；退出、管理接口返回 401 或会话失效时，页面清理当前用户数据并回到登录页。前端在切换视图或发出新请求时会取消过期请求，避免旧响应覆盖新状态。

## 验证

```powershell
# 仓库根目录
mvn test

# 前端目录
cd frontend
npm run build
```

- 后端最新结果：**47 项测试通过，0 失败、0 错误、0 跳过**，覆盖 13 个测试类。覆盖认证会话、登录失败、参数校验、自动短码重试、自定义短码格式/冲突/跨用户占用、个人隔离、分组的创建/重名/排序/删除联动、批量整批回滚、回收站软删除/恢复/彻底删除及缓存失效、状态与过期跳转、点击事件异步缓冲与坏事件隔离、分析汇总/单链接/日期窗口/访客画像 SQL，以及缓存 TTL/SCAN 清理、降级缓存容量与过期、Redis 自动恢复和恢复前旧值清理；集成测试通过 H2 的 MySQL 兼容模式执行真实 MyBatis SQL，不依赖本机 MySQL、Redis 或 `DB_PASSWORD`。
- 前端最新结果：`vue-tsc -b && vite build` 通过，113 个模块，无类型错误。
- 东京公网部署验收（2026-12-24，HTTPS 真实链路）：入口与静态资源 200、未登录 API 401、浏览器登录、空态、创建、302 跳转、点击计数、访客画像、服务重启后数据保留均通过；验收后链接/访问记录/Redis 验收键均已清理，仅保留两个账号。
- 真实浏览器验收（本地 MySQL 8 + Spring Boot + Vite + Redis）：登录；单条创建（指定自定义后缀和分组）、批量创建（原子性由后端测试覆盖）、分组创建/重命名/排序/删除与筛选、移动分组、启停、搜索/状态筛选、移入回收站、恢复、彻底删除、清空回收站、缓存联动后的跳转 403/410/404/302、点击异步落库、7/30/90 天汇总与图表、单链接详情、访客画像及来源/设备拆分；在 1440 / 1366 / 1321 / 1320 / 1024 / 768 / 390 / 360px 宽度验证页面无横向溢出，390px 下关键按钮、筛选器、记录操作和对话框控件达到 44px，空态、加载、错误、二次确认与移动端对话框均可用。验收中构造的临时分组、链接和访问明细已经清理，原有 41 条链接未被修改。
- 单机短时压测（2026-12-24，JMeter 5.6.3，固定短码重定向）：30 / 40 用户各 30 秒全部返回 302，吞吐约 5,378 / 4,999 req/s、P99 11 / 21 ms，窗口内无 Redis 降级；50 / 60 用户压力场景虽然仍全部返回 302，但分别在约 22.0 / 13.7 秒触发 Redis 命令超时并降级至进程内模式，直到重启才恢复。累计 1,043,561 次压测请求的访问记录与数据库计数一致。完整环境、口径、资源数据、风险与复测建议见[重定向压测报告](docs/loadtest/report.md)。
- 未覆盖：真实多实例部署、隔离环境长稳与容量认证、真实 Redis 故障注入后的端到端恢复验证、登录限流或验证码、CSRF 防护、完整浏览器兼容性矩阵、自有域名与云端备份/监控。缓存降级与恢复目前由使用内存替身的单元测试验证，不等同于真实 Redis 故障演练；H2 不等同于目标 MySQL；本地测试与压测数据不能替代目标环境的持续监控。

## 范围与限制

本轮参考了 [nageoffer/shortlink](https://github.com/nageoffer/shortlink) 的分组、批量创建、回收站、访问统计、短码缓存/布隆过滤、异步点击和限流等思路，现阶段按个人工作台规模取舍：

- **已具备**：账号会话隔离、单条/批量创建、自定义短码、启停、到期、分组排序与归属、回收站恢复/彻底删除、点击次数与每日趋势、单链接趋势、聚合访客画像、最近访问、带 TTL/随机抖动的 Redis 缓存、有界过期本地降级与自动恢复、限流、点击事件异步缓冲。
- **尚未实现**：修改原网址或到期时间；访问明细独立分页/按条件检索/导出；按小时、星期、地区、运营商等更细粒度分析（当前为所选天数的每日点击、浏览器/系统/设备/来源分布和最近 20 条）；用户注册、团队空间、权限角色；链接密码保护；分库分表、分布式 ID、独立消息队列与 Spring Cloud 微服务拆分。
- 当前角色只有链接所有者。`clickCount` / `lastAccessedAt` 与每日分析来自 `link_access_log` 明细，同一次访客重复打开会重复计数；每日聚合写入已有短暂异步延迟。独立访客 `uniqueVisitors` 是按“自然日 + 客户端 IP + User-Agent”加盐哈希去重得到的近似值，不设置访客 Cookie，跨天不保持同一访客身份；随机盐在进程启动时生成，重启后同一访客会被重新计数，因此该数字只适合观察趋势，不是精确的跨重启 UV。
- 管理接口依赖 Session Cookie 和服务端归属检查。当前东京实例已经配置 HTTPS、`Secure`/`HttpOnly`/`SameSite=Lax` Cookie、专用数据库账号、密码轮换与防火墙；项目仍定位为个人使用，公开部署前还应补充 CSRF 策略、登录防爆破/验证码、密钥与账户管理、日志脱敏、Redis 持久化、备份恢复与持续监控，并做并发容量评估。
- 前端构建产物在 `frontend/dist`；开发时由 Vite 提供。视图由 URL hash 切换：`#/links`、`#/groups`、`#/recycle`、`#/analytics`，不需要 history 路由回退。部署时可把前端产物交给反向代理，并把 `/api` 与 `/s/` 反向代理到后端。

## 文档与历史记录

- [接口设计与实现](docs/interface-design.md)：认证、数据口径、缓存与点击缓冲、验证结果、联调步骤。
- [OpenAPI 3.0.3](docs/openapi.json)：17 条路径、22 个操作及 34 个 Schema，可作为 Apifox 的导入来源。
- [重定向压测报告](docs/loadtest/report.md)：JMeter 测试计划、环境、吞吐与延迟、Redis 降级事件、数据一致性和后续建议。
- [东京服务器部署](docs/deployment.md)：公网地址、服务器架构、目录与服务、证书续期、备份、升级和加固说明。
- [PRODUCT.md](PRODUCT.md)：产品目标、界面原则与可访问性要求。
- [周末任务单](docs/weekend-2026-12-19.md)：2026-12-19/20 的历史计划和当时的勾选状态，不代表当前功能范围；当前能力以本 README 和接口文档为准。

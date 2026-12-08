# ShortLink 接口设计与修复验收

更新日期：2026-11-03。对应任务文件中的后端管理功能和前端联调需求。

## 接口设计

| 功能 | 方法及路径 | 请求与返回 |
| --- | --- | --- |
| 创建短链接 | POST /api/links | JSON：originalUrl 必填，expiresAt 可省略或 null；返回 id、shortUrl、shortCode、originalUrl、expiresAt |
| 查看列表 | GET /api/links | 无参数；返回全部记录，包含停用及过期记录，按 id 倒序；无记录 data 为 [] |
| 启用或停用 | PATCH /api/links/{id} | JSON：enabled 为 true 或 false；返回更新后的完整记录 |
| 访问跳转 | GET /s/{shortCode} | 有效链接返回 302 和 Location，无 JSON 响应体；不存在 404、停用 403、过期 410 |

请求示例：`PATCH /api/links/1`，`Content-Type: application/json`，请求体 `{"enabled":false}`。重新启用传 `{"enabled":true}`。

创建、列表、状态修改成功时为 HTTP 200，JSON 使用 `{code:1,msg:"success",data:...}`；失败使用 `{code:0,msg:错误说明,data:null}`。所有日期字段使用 `yyyy-MM-dd HH:mm:ss`，无时区，按服务器本地时间解释。创建时非空 expiresAt 必须晚于当前时间。

状态修改 id 必须为正整数，enabled 不可省略或为 null。无效参数或错误 JSON 返回 400，不存在的记录返回 404，不支持的 Content-Type 返回 415，内部错误返回 500。只修改 enabled，不修改原网址和有效期；重复设置相同状态成功。重新启用过期记录后仍返回 410，同时停用且过期优先返回 403。

前端直接使用创建响应 id 操作状态，列表用服务地址 + /s/ + shortCode 拼接短链接。复制、提交中禁用按钮和操作提示由前端处理，无需新增接口。本次不增加登录、统计、缓存、分页搜索，也未实现前端页面。

## 本次已修复

- 状态修改路由从 /api/{id} 修正为 /api/links/{id}。
- 请求增加 @Valid，拦截 enabled 缺失/null，避免空 SET SQL。
- Mapper 更新返回 int，显式绑定 SQL 参数，简化为固定 UPDATE。
- 服务在事务内先更新再查询记录，处理不存在的 ID，不把受影响行数为 0 误判为不存在，支持重复设置。
- 非数字和溢出的 ID 返回 400，避免落入通用异常处理后返回 500。
- 创建响应增加 id；列表和状态修改时间字段与创建接口统一格式。前端若曾按 ISO T 格式解析列表时间，需要同步调整。
- 补齐旧测试替身缺少的 Mapper 方法，应用启动测试改用独立内存数据库，不依赖个人数据库密码。

## 验证结果

`mvn test`：14 项测试通过，0 失败、0 错误。覆盖参数校验、短码冲突重试、列表、跳转、应用启动，以及通过 H2 MySQL 兼容模式执行实际 Mapper SQL 的完整流程。

完整流程覆盖创建返回 ID、列表日期格式、停用及重复停用、启用及重复启用、数据库状态与响应一致、有效期不变、过期后重新启用仍返回 410、非法参数不改变数据库、缺失记录 404、错误 Content-Type 415。

验证边界：本次数据库测试使用 H2，并未连接目标 MySQL；MySQL 的唯一索引、大小写排序规则和并发行为仍需部署环境联调。前端页面联调尚未执行。Apifox 接口状态保留为开发中。

## 联调步骤

1. 启动本地服务，Apifox 使用 http://localhost:8080。
2. 创建短链接，记录响应 id 和 shortCode；查询列表确认保存。
3. 访问短链接，关闭自动跟随重定向，检查 302、Location 和 Cache-Control: no-store。
4. 发送 enabled:false，确认列表状态为 false，访问返回 403。
5. 发送 enabled:true，确认未过期链接恢复 302；重复设置仍成功。
6. 对过期记录启用后确认访问仍返回 410；检查不存在 ID 和错误参数分别返回 404、400。

完整请求、响应模型及示例见同目录 openapi.json；Apifox ShortLink 项目包含对应四个接口。

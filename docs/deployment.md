# ShortLink 东京服务器部署

> 部署日期：2026-12-24。当前实例是真实可访问的个人短链服务，源码仍是本仓库工作区中的版本。

## 访问地址

| 项目 | 地址 |
| --- | --- |
| 应用入口 | <https://198.13.62.211.sslip.io> |
| 主机 | `root@198.13.62.211`，东京 Vultr，Ubuntu 24.04.5 |
| 规格 | 1 vCPU · 1 GiB RAM · 2.3 GiB Swap · 23 GB 磁盘 |
| 短链前缀 | `https://198.13.62.211.sslip.io/s/{shortCode}` |

使用 `sslip.io` 的通配 DNS 把 IP 映射成可签发证书的主机名；它不是自有域名。后续有自有域名时，把 A 记录指向 `198.13.62.211`，再更新 Certbot 证书、`SHORT_LINK_BASE_URL` 并重启即可。

**生产密码与仓库默认值不同。** 两个账号的密码都已改为随机强密码；登录凭据保存在本机被忽略的 `.tools/tokyo-credentials.json`，服务器只保存 PBKDF2 哈希。README 与 `schema.sql` 中的默认密码仅用于本地初始化，公网实例已失效。

## 架构

```text
浏览器 / 短链访客
        │ HTTPS 443
        ▼
Nginx 1.24  ── /assets、/ → /opt/shortlink/frontend（Vue 静态文件）
        └──── /api/、/s/ ──→ 127.0.0.1:8080
                                   │
                         systemd: shortlink.service
                         OpenJDK 21 · Spring Boot 4.1.1
                                   │
                  ┌────────────────┴───────────────┐
                  ▼                                ▼
       MySQL 8.0.46（127.0.0.1:3306）   Redis 7.0.15（127.0.0.1:6379）
       shortLink 数据库，专用账号        短码缓存、布隆过滤、限流、点击队列
```

- 80/443 是实例仅有的公网应用端口；MySQL 与 Redis 只绑定本机。UFW 保留原有 SSH 和 WireGuard/VPN 规则，并额外允许 80/tcp、443/tcp。
- HTTP 请求 301 到 HTTPS。证书签发给 `198.13.62.211.sslip.io`，由 Certbot 的 systemd timer 自动续期；部署当天执行 `certbot renew --dry-run` 模拟续期成功。
- 当前没有独立消息队列或负载均衡；这是单机个人工作台，不是多实例集群。

## 服务器上的文件

| 路径 | 作用 |
| --- | --- |
| `/opt/shortlink/shortlink.jar` | 2026-12-24 本地构建并上传的 Spring Boot jar |
| `/opt/shortlink/frontend/` | 本地 `vite build` 生成的静态文件（目录 755、文件可读） |
| `/opt/shortlink/logs/` | 应用日志目录，属主 `shortlink` |
| `/etc/shortlink/shortlink.env` | 生产环境变量，属主 root、权限 600 |
| `/etc/systemd/system/shortlink.service` | 应用服务单元 |
| `/etc/nginx/sites-available/shortlink` | Nginx 站点；`/etc/nginx/sites-enabled/shortlink` 指向它 |
| `/etc/mysql/mysql.conf.d/99-shortlink.cnf` | MySQL 内存与字符集/时区调优 |
| `/etc/letsencrypt/live/198.13.62.211.sslip.io/` | HTTPS 证书 |

应用以独立的 `shortlink` 系统用户运行，`/opt/shortlink` 归 root 只读管理；环境文件、数据库密码只对 root 可读。数据库使用单独的最小权限账号 `shortlink`，不是 root。

### 关键运行参数

- JVM：`-Xms128m -Xmx320m -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8`。
- 生产环境：`SHORT_LINK_BASE_URL=https://198.13.62.211.sslip.io`、`SERVER_ADDRESS=127.0.0.1`；Spring Session Cookie 在 HTTPS 下启用 `Secure`、`HttpOnly`、`SameSite=Lax`。
- MySQL 调低了 buffer pool、连接数和关闭了 `performance_schema`，以适配 1 GiB 主机。实测调优后 MySQL RSS 从约 250 MB 降到约 143 MB。
- 部署完成后空库约占用：系统已用约 641 MiB，可用约 314 MiB，Swap 使用约 67 MiB。服务刚启动时内存占用可能更高；建议继续观察 OOM 与 swap 趋势。

## 验证结果

2026-12-24 用真实公网地址完成：

- HTTPS 证书校验通过，入口返回 200；`/api/auth/me` 未登录返回 401；页面静态资源均 200。
- 用生产账号在真实浏览器登录，空库状态正常；创建自定义短码 `deploy-check`、访问它得到 302 到原网址并带 `no-store`，随后页面累计点击从 0 变 1，分析页与访客画像同步显示。
- 重启 `shortlink.service` 后账号会话需要重新登录，但链接、点击次数与统计记录均保留，短链仍返回 302。
- 验证结束后通过管理 API 彻底删除了验收链接并清空 Redis；数据库现有 2 个账号，`short_link`、`link_group`、`link_access_log` 均为 0 行。凭证在验收中已轮换，不保留仓库默认密码。
- 本地开发机的出口访问公网 80 曾超时；服务器上验证 HTTP 为 301 到 HTTPS，公网 443 正常。对外分享请始终使用 `https://` 地址。

## 运维命令

在装有 SSH 密钥的本机执行：

```powershell
# 状态与内存
ssh root@198.13.62.211 "systemctl status shortlink --no-pager; free -m; df -h /"

# 最近应用日志
ssh root@198.13.62.211 "journalctl -u shortlink -n 100 --no-pager"

# 重启应用（先确认 Redis/MySQL 正常）
ssh root@198.13.62.211 "systemctl restart shortlink && systemctl is-active shortlink"

# 配置检查 / 重载 Nginx
ssh root@198.13.62.211 "nginx -t && systemctl reload nginx"
```

数据库备份示例（只读备份到服务器 `/var/backups`，不要把密码写进 shell 历史）：

```bash
install -d -m 700 /var/backups/shortlink
mysqldump --single-transaction --routines --triggers shortLink \
  | gzip > /var/backups/shortlink/shortLink-$(date +%F-%H%M).sql.gz
```

建议定期把备份文件复制到服务器之外。MySQL 和 Redis 的数据目录都在系统盘；当前没有单独配置 Redis 持久化，这不会影响 MySQL 中的链接、访问记录与账号数据，只会在重启后需要重新预热缓存。

## 发布升级

1. 本机运行 `mvn test` 和 `mvn -DskipTests package`，前端运行 `npm run build`。
2. 把 `target\ShortLink-0.0.1-SNAPSHOT.jar` 上传到服务器 `/opt/shortlink/shortlink.jar`（新文件先写临时文件名再原子替换），属主 root。
3. 把 `frontend\dist` 同步到 `/opt/shortlink/frontend`。**保留 755 目录权限**：`chmod 755 /opt/shortlink/frontend && chmod -R u+rwX,go+rX /opt/shortlink/frontend`，然后 `systemctl reload nginx`。
4. `systemctl restart shortlink`，等待 8080 端口就绪（约 15 秒），按上一节检查日志并用 HTTPS 入口做一次登录/跳转冒烟测试。
5. 数据库结构变更要先备份，再导入/执行相应迁移；不要直接覆盖数据目录。

## 证书与后续加固

- 检查证书：`certbot certificates`；模拟续期：`certbot renew --dry-run --non-interactive --no-random-sleep-on-renew`。Renewal 配置在 `/etc/letsencrypt/renewal/`，定时器 `certbot.timer` 会在证书临近到期时自动续期。HSTS 尚未启用，可在自有域名稳定后按需添加。
- 生产环境已做的加固：随机账号密码、最小权限数据库用户、MySQL/Redis 仅监听回环、UFW 仅放行必要端口、HTTPS、Session Cookie 的 `Secure`/`HttpOnly`/`SameSite=Lax`、服务只读文件系统与独立用户。
- 仍需注意：仓库含本地注册账号和示例口令，不能直接作为多租户 SaaS；当前没有注册、邮箱找回、验证码、CSRF Token、登录限流/锁定、审计后台与异地备份。`sslip.io` 只是临时入口。若用于持续对外服务，建议换自有域名、配置云端防火墙、监控与告警、数据库备份与 Redis 持久化，并先做 CAP/权限边界和依赖升级评估。

## 本地压测与文档

重定向性能、Redis 降级事件与容量建议见[压测报告](loadtest/report.md)；接口与数据口径见[接口设计](interface-design.md)及 [OpenAPI 文档](openapi.json)。

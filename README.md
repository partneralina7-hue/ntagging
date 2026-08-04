# ntagging 外贸官网

ntagging 是面向国际 B2B 客户的电子标签、RFID 产品和手腕带展示与询盘官网。首期只支持产品内容、WhatsApp/邮件联系和站内询盘，不提供购物车、在线支付、订单、库存、会员、多币种或多语言。

固定品牌口径为英文名称 `ntagging`、联系邮箱 `info@ntagging.com`、WhatsApp `+86 181 7565 3911`；公共站点当前只提供英文内容，价格统一通过询盘沟通。

## 已实现范围

### 公共官网

- 首页、产品筛选与分页、产品详情、About、Contact、Privacy、Cookies、Terms 和安全 404/错误页。
- 产品详情展示已发布商品的图片、SKU、描述、特点、规格、应用、资料文件及相关推荐，不展示固定价格。
- WhatsApp 消息带商品名称、SKU 和当前页面 URL；站内询盘记录联系信息、项目描述和公开参考编号。
- 服务端渲染、每页 title/description/canonical/Open Graph、产品 `Product` JSON-LD、全分页 Sitemap 和 Robots。
- 公共页面不使用广告或分析 Cookie；Cookie Notice 只记录关闭提示的偏好。后台使用必要的 Session 与 CSRF Cookie。
- Nuxt 响应统一设置 `nosniff`、禁止 iframe、严格来源策略和摄像头/麦克风/定位权限限制。

### 管理后台

- Spring Security 服务器 Session 登录、退出、会话校验、CSRF、防 Session fixation、登录失败限流和修改密码。
- 分类新增、编辑、排序、发布/停用和受约束删除。
- 商品新增、编辑、筛选、发布/下架、推荐、图片/资料上传和删除。
- 询盘筛选、状态、内部备注和安全 CSV 导出。
- 首管理员通过部署环境变量一次性初始化；项目不包含默认账号、默认密码或管理员创建接口。

公司介绍和联系方式首期固定维护，不提供后台内容编辑。现有 About 页面只说明产品范围与询盘方式；工厂、产能、OEM/ODM、认证、客户数量和其它公司成果必须在取得真实材料后再补充。

## 数据与边界

首期只有四张业务表：

| 数据表 | 职责 |
| --- | --- |
| `admin_users` | 管理员用户名、BCrypt 密码摘要和启用状态 |
| `product_categories` | 分类层级、Slug、排序和发布状态 |
| `products` | 商品内容、JSON 展示字段、SEO、推荐和发布状态 |
| `inquiries` | 站内询盘、来源商品、处理状态和内部备注 |

Flyway 只包含 `V1__create_core_tables.sql`。商品图集、规格、特点和应用场景继续保存在 `products` JSON 字段，不建立平行表。公共 API 只返回已发布分类和商品；实体不直接作为接口响应。

## 技术与目录

- 前端：Nuxt 3、Vue 3、TypeScript、Vitest，要求 Node.js 24。
- 后端：Spring Boot 3.5、Java 21、Spring Security、Spring Data JPA、Flyway。
- 生产数据库目标：MySQL 8。上线前必须在目标 MySQL 8 环境完成迁移和集成测试。
- 文件：当前 `StorageService` 使用 `LocalStorageService` 写入受控本地目录；生产若改用 S3 兼容对象存储，应新增同一接口实现并完成迁移、回滚与备份验证。

```text
ntagging
├─ frontend\   公共 SSR 官网、后台 SPA、Nitro 路由与前端测试
├─ backend\    认证、目录、上传、询盘 API、Flyway 与集成测试
├─ docs\       已确认方案和实施计划
└─ README.md   长期开发、部署与运维入口
```

## 环境变量

### 后端生产/本地运行

| 变量 | 必填 | 说明 |
| --- | --- | --- |
| `DB_URL` | 是 | ntagging MySQL JDBC URL；生产启用 TLS |
| `DB_USERNAME` | 是 | 最小权限数据库账号 |
| `DB_PASSWORD` | 是 | 数据库密码，只由部署密钥注入 |
| `STORAGE_ROOT` | 是 | 本地上传绝对根目录，进程需有读写权限 |
| `SESSION_COOKIE_SECURE` | 否 | 默认 `true`；仅本机 HTTP 调试时显式设为 `false` |
| `TRUSTED_PROXY_CIDRS` | 否 | 逗号分隔的实际边缘代理 IPv4/IPv6 CIDR；默认空值并忽略所有转发头 |
| `ADMIN_BOOTSTRAP_USERNAME` | 首次可选 | 与密码成对临时设置，用于空表首管理员初始化 |
| `ADMIN_BOOTSTRAP_PASSWORD` | 首次可选 | 12–72 位无空格可打印 ASCII，且包含 ASCII 大小写字母、数字和符号 |

### 前端

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `NUXT_PUBLIC_SITE_URL` | `http://localhost:3000` | 公网站点绝对 URL；生产必须是真实 HTTPS 域名 |
| `NUXT_PUBLIC_API_BASE` | `/api` | 浏览器同源 API 前缀 |
| `NUXT_API_BASE_INTERNAL` | `http://localhost:8080/api` | Nuxt SSR 访问后端的内部地址，不下发浏览器 |

### 后端集成测试

`NTAGGING_TEST_DB_URL`、`NTAGGING_TEST_DB_USERNAME`、`NTAGGING_TEST_DB_PASSWORD` 只指向获授权的测试 Schema。测试数据必须使用唯一前缀并精确清理，禁止使用生产库。

## Windows PowerShell 开发命令

### 前端

```powershell
Set-Location D:\ntaggingcode\ntagging\frontend
npm ci
npm test -- --run
npm run build
npm run dev
```

生产构建本地预览：

```powershell
node .output\server\index.mjs
```

### 后端

先在当前 PowerShell 进程注入所需环境变量，再执行：

```powershell
Set-Location D:\ntaggingcode\ntagging\backend
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd spring-boot:run
```

系统 `JAVA_HOME` 必须指向真实 Java 21 安装目录。数据库凭据不得写入仓库、命令脚本、日志或测试报告。

## 首管理员初始化

1. 确认 `admin_users` 为空。
2. 在首次启动的部署配置中临时同时设置 `ADMIN_BOOTSTRAP_USERNAME` 和 `ADMIN_BOOTSTRAP_PASSWORD`。
3. 启动后端。服务使用 MySQL 数据库锁和事务，多个实例并发首启也最多创建一个启用管理员；已有管理员时不会覆盖密码或新增账号。
4. 验证登录成功后，立即从部署配置移除两个变量并重启。
5. 后续改密只使用后台 `Change password` 页面；成功后当前 Session 会失效并返回登录页。

只配置其中一个变量会让启动失败，错误信息不会包含配置值。不得把初始化凭据加入 README、示例文件或镜像。

## 部署与运维

- 反向代理将 `/api` 和 `/uploads` 原样转发到 Spring Boot，其余请求转发到 Nuxt；保持同源以发送后台 Session/CSRF Cookie。
- 后端必须阻断公网直连；边缘代理必须覆盖而不是追加客户端传入的 `X-Forwarded-For`，并把所有实际代理网段配置到 `TRUSTED_PROXY_CIDRS`。应用只在直连地址命中可信 CIDR 后从右向左解析代理链，否则只使用容器远端地址。
- 登录失败状态是单进程、有界的应用内保护；多实例和公网流量仍必须在边缘按客户端地址配置共享限流，不能把应用内窗口作为唯一防护。
- 生产全站只开放 HTTPS。HSTS 在确认域名和子域均可长期 HTTPS 后由边缘代理配置；应用不设置可能误伤本地环境的 HSTS，也不盲加会破坏 Nuxt hydration 的 CSP。
- `STORAGE_ROOT` 不应位于发布包或临时目录。数据库和本地上传目录应纳入同一恢复点的定期备份，并实际演练恢复；切换对象存储前要先制定已有 URL 的迁移与回滚方案。
- 日志、监控和错误采集不得记录密码、Cookie、CSRF Token、数据库凭据、询盘完整正文或上传文件内容。

## 上线检查

- [ ] 真实商品图片、英文名称、SKU、规格、公司英文介绍、地址与认证材料已经业务确认；未确认内容不发布。
- [ ] 目标 MySQL 8 执行 Flyway、全部后端集成测试和四业务表结构核验。
- [ ] `NUXT_PUBLIC_SITE_URL` 为真实 HTTPS 域名，Sitemap、Robots、canonical 和 JSON-LD URL 正确。
- [ ] `/api`、`/uploads`、Session Cookie、CSRF、请求大小和代理超时完成联调。
- [ ] 首管理员已创建，两个 bootstrap 变量已移除并重启验证。
- [ ] 数据库与上传文件完成备份、恢复演练和最小权限核对。
- [ ] Privacy、Cookies、Terms 与实际部署的服务提供方、跨境处理方式和联系方式一致。
- [ ] 前端 `npm test -- --run`、`npm run build`、`npm audit` 与后端 `test`、`package` 均通过。

详细实施背景见 `docs\superpowers\plans\2026-08-04-ntagging-b2b-website.md`。

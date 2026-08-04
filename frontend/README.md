# ntagging Frontend

本目录包含 ntagging 英文公共 SSR 官网、后台管理 SPA、SEO 服务端路由和 Vitest 测试。

## 实现入口

| 能力 | 入口与复用方式 |
| --- | --- |
| 公共页面 | `pages\`；页面通过 `usePageSeo` 设置唯一元数据与 canonical |
| 商品目录与询盘 | `services\catalog.ts`；页面和组件不得自行复制 API 契约 |
| 后台认证与管理 | `services\admin.ts`；统一管理 CSRF、Session 过期和安全错误 |
| 公共/后台布局 | `layouts\default.vue`、`layouts\admin.vue`；后台页面统一使用 `admin-auth` 中间件 |
| Sitemap/Robots | `server\routes\` 与 `server\utils\`；Sitemap 必须校验并消费全部商品分页，分页异常、目录故障或超过 50,000 URL 时返回 503 |
| SEO 工具 | `utils\seo.ts`、`composables\usePageSeo.ts`；结构化数据不得加入价格、库存或评价 |
| Cookie Notice | `components\site\CookieNotice.vue`；只记录必要的关闭提示偏好 |

公共页面包括 Home、Products、产品详情、About、Contact、Privacy、Cookies、Terms 和错误页。后台包括登录、Dashboard、分类、商品、询盘和修改密码。首期不实现购物车、支付、订单、库存、会员、多语言、广告或分析追踪。

## 环境要求与变量

- Node.js 24，npm 使用仓库锁文件。
- `NUXT_PUBLIC_SITE_URL`：公开绝对站点地址，本地默认 `http://localhost:3000`，生产必须设置真实 HTTPS 域名。
- `NUXT_PUBLIC_API_BASE`：浏览器 API 前缀，默认 `/api`。
- `NUXT_API_BASE_INTERNAL`：SSR 内部 API 地址，默认 `http://localhost:8080/api`，不得包含公网不应暴露的凭据。

## Windows PowerShell 命令

```powershell
Set-Location D:\ntaggingcode\ntagging\frontend
npm ci
npm test -- --run
npm run build
npm run dev
```

构建后预览：

```powershell
node .output\server\index.mjs
```

依赖审计：

```powershell
npm audit
```

## 部署约定

- Nuxt 运行在 Node server preset；反向代理把 `/api` 与 `/uploads` 转发到后端，其余路径转发到 Nuxt。
- 公共 SSR 请求通过 `NUXT_API_BASE_INTERNAL` 访问后端，浏览器请求使用同源 `NUXT_PUBLIC_API_BASE`。
- `nuxt.config.ts` 统一下发 `nosniff`、`DENY` frame、严格来源和浏览器权限响应头。HSTS 由已启用 HTTPS 的生产代理设置。
- 后台依赖 HttpOnly `JSESSIONID` 与可由 SPA 回送 Header 的 `XSRF-TOKEN`；禁止把密码、Session 或长期令牌写入 `localStorage`、`sessionStorage`、日志或页面状态。
- 后台初始化和改密密码统一为 12–72 位无空格可打印 ASCII，并必须包含 ASCII 大小写字母、数字和符号；该边界保证进入 BCrypt 前不超过 72 UTF-8 字节。
- 新增公共页面必须使用 `usePageSeo`，新增后台页面必须设置 `noindex,nofollow` 并复用 `admin` 布局和守卫。
- 公共站点当前没有可选追踪 Cookie，因此不得增加虚假的营销 Cookie 接受流程。若将来增加追踪，必须先确认合规口径并重新设计选择与撤回机制。

生产上线同时遵循根目录 `README.md` 的 MySQL 8、首次管理员、HTTPS、备份和上线检查要求。

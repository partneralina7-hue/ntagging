# ntagging B2B 外贸官网 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `subagent-driven-development` or `executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 构建一个面向欧美客户的英文 B2B 产品展示与询盘官网，并提供商品分类、商品、图片和询盘后台管理能力。

**Architecture:** 前端使用 Nuxt 3 同时承载服务端渲染的公共官网和登录保护的后台界面；后端使用 Spring Boot 3.5 提供 REST API，以 MySQL 8 保存四类核心数据。图片通过 `StorageService` 隔离存储方式，开发环境使用本地目录，生产环境可替换为 S3 兼容对象存储而不改变业务接口。

**Tech Stack:** Nuxt 3、Vue 3、TypeScript、Vitest、Spring Boot 3.5.16、Java 21、Spring Security、Spring Data JPA、Flyway、MySQL 8、JUnit 5。

## Global Constraints

- 公司英文名称固定为 `ntagging`。
- 默认语言固定为英文，首期不提供语言切换。
- WhatsApp 固定号码为 `+86 181 7565 3911`，联系邮箱固定为 `info@ntagging.com`。
- 首期是 B2B 询盘商城，不实现购物车、在线支付、订单、库存、会员、多币种和多语言。
- 商品不展示固定价格，主要行动按钮统一使用 `Get a Quote` 或 `Contact Us on WhatsApp`。
- 数据表仅限 `admin_users`、`product_categories`、`products`、`inquiries`；新增第五张业务表必须重新获得人类确认。
- 公司能力、认证、客户、产能和商品规格不得使用未经确认的虚构事实。
- 所有代码、注释、配置和 Markdown 使用 UTF-8；项目命令必须可在 Windows PowerShell 中执行。

---

### Task 1: 建立前后端工程与品牌资源

**Files:**
- Create: `frontend\package.json`
- Create: `frontend\nuxt.config.ts`
- Create: `frontend\tsconfig.json`
- Create: `frontend\app.vue`
- Create: `frontend\assets\css\main.css`
- Create: `frontend\public\images\ntagging-logo.png`
- Create: `backend\pom.xml`
- Create: `backend\src\main\java\com\ntagging\NtaggingApplication.java`
- Create: `backend\src\main\resources\application.yml`
- Create: `backend\src\test\resources\application-test.yml`
- Modify: `.gitignore`

**Interfaces:**
- Produces: Nuxt 应用入口、Spring Boot 应用入口、环境变量 `NUXT_PUBLIC_API_BASE`、`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`STORAGE_ROOT`。
- Consumes: 用户提供的 ntagging Logo 原图。

- [ ] **Step 1: 写入工程配置测试**

  创建 `frontend\tests\config.test.ts`，读取 Nuxt 配置并断言默认站点名称为 `ntagging`、默认 API 前缀为 `/api`。创建 `backend\src\test\java\com\ntagging\ApplicationContextTest.java`，使用 `@SpringBootTest` 断言应用上下文能够创建。

- [ ] **Step 2: 验证测试因工程入口尚不存在而失败**

  运行 `npm test -- --run tests/config.test.ts`，预期因缺少 Nuxt 配置失败；运行 `mvnw.cmd test -Dtest=ApplicationContextTest`，预期因应用入口或配置缺失失败。

- [ ] **Step 3: 创建最小工程**

  Nuxt 配置启用 SSR、全局 CSS、站点标题和运行时 API 地址。Spring Boot 引入 Web、Validation、Security、Data JPA、Flyway、MySQL、测试依赖，并以 Java 21 编译。配置只读取环境变量，不提交真实数据库密码。

- [ ] **Step 4: 保存 Logo 并验证文件**

  将附件原图复制为 `frontend\public\images\ntagging-logo.png`，重新读取图片尺寸和 PNG 文件头，确认没有转码、裁剪或重绘。

- [ ] **Step 5: 安装依赖并验证工程测试通过**

  在 `frontend` 运行 `npm install` 与 `npm test -- --run tests/config.test.ts`；在 `backend` 运行 `mvnw.cmd test -Dtest=ApplicationContextTest`。两个测试均应通过。

### Task 2: 建立后端最小数据模型和公共只读目录接口

**Files:**
- Create: `backend\src\main\resources\db\migration\V1__create_core_tables.sql`
- Create: `backend\src\main\java\com\ntagging\catalog\category\Category.java`
- Create: `backend\src\main\java\com\ntagging\catalog\category\CategoryRepository.java`
- Create: `backend\src\main\java\com\ntagging\catalog\category\CategoryService.java`
- Create: `backend\src\main\java\com\ntagging\catalog\product\Product.java`
- Create: `backend\src\main\java\com\ntagging\catalog\product\ProductRepository.java`
- Create: `backend\src\main\java\com\ntagging\catalog\product\ProductService.java`
- Create: `backend\src\main\java\com\ntagging\catalog\CatalogController.java`
- Test: `backend\src\test\java\com\ntagging\catalog\CatalogDatabaseIntegrationTest.java`

**Interfaces:**
- Produces: `GET /api/categories`、`GET /api/products`、`GET /api/products/{slug}`。
- Produces: `ProductSummaryResponse` 与 `ProductDetailResponse`，其中 ID 统一以字符串传输。
- Consumes: Task 1 的 Spring Boot 基础工程和数据库连接。

- [ ] **Step 1: 编写失败的数据库集成测试**

  测试使用随机前缀插入一个已发布分类、一个草稿分类、一个已发布商品和一个草稿商品；调用真实 Controller 入口后断言公共列表只返回已发布数据，Slug 详情能返回图片、特点、规格和应用场景，测试结束后按随机前缀精确清理并反查数量为零。

- [ ] **Step 2: 运行测试并确认因表和接口不存在而失败**

  使用 `mvnw.cmd test -Dtest=CatalogDatabaseIntegrationTest`，预期失败点是 Flyway 表或 `CatalogController` 尚不存在。

- [ ] **Step 3: 创建四张已确认表**

  SQL 为四张表定义主键、创建更新时间、发布状态及唯一约束；`products.category_id` 与 `inquiries.product_id` 使用外键，图片、特点、规格和应用场景使用 MySQL JSON 字段。不得创建图片表、规格表、订单表或库存表。

- [ ] **Step 4: 实现公共目录查询**

  `CategoryService.listPublished()` 只返回启用分类；`ProductService.listPublished(categorySlug, keyword, page, size)` 使用数据库分页并限制最大页大小；`ProductService.getPublishedBySlug(slug)` 对草稿和不存在商品统一返回 404。

- [ ] **Step 5: 运行数据库集成测试**

  使用 `application-test.yml` 指向经确认的 MySQL 测试 Schema，运行 `mvnw.cmd test -Dtest=CatalogDatabaseIntegrationTest`。断言真实插入、查询、过滤和清理全部通过。

### Task 3: 实现管理员认证与受保护接口

**Files:**
- Create: `backend\src\main\java\com\ntagging\security\SecurityConfig.java`
- Create: `backend\src\main\java\com\ntagging\security\AdminUser.java`
- Create: `backend\src\main\java\com\ntagging\security\AdminUserRepository.java`
- Create: `backend\src\main\java\com\ntagging\security\AdminAuthenticationService.java`
- Create: `backend\src\main\java\com\ntagging\security\AuthController.java`
- Test: `backend\src\test\java\com\ntagging\security\AdminAuthenticationIntegrationTest.java`

**Interfaces:**
- Produces: `POST /api/admin/auth/login`、`POST /api/admin/auth/logout`、`GET /api/admin/auth/session`、`PUT /api/admin/auth/password`。
- Produces: HttpOnly、Secure、SameSite=Lax 的短期后台会话 Cookie。
- Consumes: `admin_users` 表。

- [ ] **Step 1: 编写认证失败测试**

  测试覆盖正确密码建立会话、错误密码返回 401、停用账号拒绝登录、未登录访问 `/api/admin/**` 返回 401、连续失败触发短时限制以及修改密码后旧密码失效。

- [ ] **Step 2: 验证测试因认证服务不存在而失败**

  运行 `mvnw.cmd test -Dtest=AdminAuthenticationIntegrationTest`，确认失败由缺少认证入口产生。

- [ ] **Step 3: 实现最小后台认证**

  密码使用 BCrypt；会话由 Spring Security 管理，后端仅允许一个 `ADMIN` 权限层级；登录失败按用户名与来源地址组合限制频率，响应不得透露账号是否存在。

- [ ] **Step 4: 运行认证测试**

  再次运行指定测试并确认所有认证和访问控制场景通过。

### Task 4: 实现分类、商品、图片与询盘管理 API

**Files:**
- Create: `backend\src\main\java\com\ntagging\admin\AdminCategoryController.java`
- Create: `backend\src\main\java\com\ntagging\admin\AdminProductController.java`
- Create: `backend\src\main\java\com\ntagging\storage\StorageService.java`
- Create: `backend\src\main\java\com\ntagging\storage\LocalStorageService.java`
- Create: `backend\src\main\java\com\ntagging\inquiry\Inquiry.java`
- Create: `backend\src\main\java\com\ntagging\inquiry\InquiryService.java`
- Create: `backend\src\main\java\com\ntagging\inquiry\InquiryController.java`
- Create: `backend\src\main\java\com\ntagging\admin\AdminInquiryController.java`
- Test: `backend\src\test\java\com\ntagging\admin\AdminCatalogIntegrationTest.java`
- Test: `backend\src\test\java\com\ntagging\inquiry\InquiryIntegrationTest.java`

**Interfaces:**
- Produces: `/api/admin/categories` 与 `/api/admin/products` 的增删改查、发布和排序接口。
- Produces: `POST /api/admin/uploads`，只接受 JPEG、PNG、WebP 和 PDF，返回受控资源 URL。
- Produces: `POST /api/inquiries` 与 `/api/admin/inquiries` 查询、状态、备注、CSV 导出接口。
- Consumes: Task 2 数据服务与 Task 3 管理员会话。

- [ ] **Step 1: 编写失败的管理链路测试**

  分类测试覆盖唯一 Slug、父级存在、停用分类不能发布新商品；商品测试覆盖唯一 SKU/Slug、必填英文名称、发布状态、推荐排序和分类引用；上传测试覆盖允许类型、伪造扩展名、超限文件与路径穿越文件名。

- [ ] **Step 2: 编写失败的询盘链路测试**

  使用真实公共入口提交包含姓名、公司、国家、邮箱、数量、商品和留言的询盘，断言生成不可预测公开编号；覆盖无效邮箱、超长内容、隐藏蜜罐字段、频率限制、后台状态和备注更新以及 CSV 注入字符转义。

- [ ] **Step 3: 运行测试确认接口缺失导致失败**

  运行 `mvnw.cmd test -Dtest=AdminCatalogIntegrationTest,InquiryIntegrationTest`，确认两个测试类均在预期缺失点失败。

- [ ] **Step 4: 实现最小管理 API**

  Controller 只处理 HTTP 契约，校验和事务位于 Service；删除已被商品引用的分类时返回冲突；删除商品只影响该商品，不级联删除询盘；所有管理入口必须经过后台认证。

- [ ] **Step 5: 实现受控文件存储**

  `StorageService.store(file, purpose)` 返回不可执行的资源路径；服务根据文件头和 MIME 双重校验，生成服务端文件名并禁止使用原始文件名作为路径。生产 S3 实现通过同一接口接入。

- [ ] **Step 6: 运行管理与询盘测试**

  再次运行两个指定测试类，确认真实数据库状态、认证边界、上传校验和清理断言通过。

### Task 5: 实现英文公共官网

**Files:**
- Create: `frontend\layouts\default.vue`
- Create: `frontend\components\site\SiteHeader.vue`
- Create: `frontend\components\site\SiteFooter.vue`
- Create: `frontend\components\catalog\ProductCard.vue`
- Create: `frontend\components\catalog\ProductFilters.vue`
- Create: `frontend\composables\useContact.ts`
- Create: `frontend\services\catalog.ts`
- Create: `frontend\pages\index.vue`
- Create: `frontend\pages\products\index.vue`
- Create: `frontend\pages\products\[slug].vue`
- Create: `frontend\pages\about.vue`
- Create: `frontend\pages\contact.vue`
- Create: `frontend\pages\privacy.vue`
- Create: `frontend\pages\cookies.vue`
- Create: `frontend\pages\terms.vue`
- Test: `frontend\tests\public-site.test.ts`
- Test: `frontend\tests\whatsapp.test.ts`

**Interfaces:**
- Produces: `buildWhatsAppUrl({ productName, sku, pageUrl })`。
- Consumes: Task 2 公共分类与商品 API、Task 4 询盘 API。

- [ ] **Step 1: 编写 WhatsApp 链接失败测试**

  断言号码被规范化为 `8618175653911`，消息包含产品名称、SKU 和页面绝对 URL，空商品上下文生成通用询盘文案，所有消息内容经过 `encodeURIComponent` 编码。

- [ ] **Step 2: 编写公共页面失败测试**

  使用 Nuxt 测试环境断言首页有唯一 H1、分类与推荐区域；产品列表可组合分类和关键词；详情页存在图片替代文本、规格、相关商品及询盘入口；联系表单具有可访问标签和错误摘要。

- [ ] **Step 3: 运行测试确认页面和组合函数不存在**

  运行 `npm test -- --run tests/whatsapp.test.ts tests/public-site.test.ts`，确认失败原因是待实现文件缺失。

- [ ] **Step 4: 实现品牌视觉与公共页面**

  使用 Logo 的蓝色体系、清晰英文排版、响应式网格和可见焦点状态。首页首屏直接表达 RFID / NFC Tags & Cards & Wristbands 与 OEM/ODM 询盘价值，不展示未经确认的客户数量、认证或产能数字。

- [ ] **Step 5: 接入目录与询盘 API**

  所有请求集中在 `services\catalog.ts`；服务端请求使用内部 API 地址，浏览器请求使用公开 API 地址。加载失败显示可恢复状态，不把草稿或接口错误伪装为空商品。

- [ ] **Step 6: 运行公共页面测试**

  再次运行两个指定测试文件，确认筛选、详情、WhatsApp 和联系表单行为通过。

### Task 6: 实现后台管理界面

**Files:**
- Create: `frontend\layouts\admin.vue`
- Create: `frontend\middleware\admin-auth.ts`
- Create: `frontend\services\admin.ts`
- Create: `frontend\pages\admin\login.vue`
- Create: `frontend\pages\admin\index.vue`
- Create: `frontend\pages\admin\categories.vue`
- Create: `frontend\pages\admin\products\index.vue`
- Create: `frontend\pages\admin\products\new.vue`
- Create: `frontend\pages\admin\products\[id].vue`
- Create: `frontend\pages\admin\inquiries.vue`
- Test: `frontend\tests\admin.test.ts`

**Interfaces:**
- Produces: 登录保护的后台路由、分类表单、商品表单、图片上传、发布控制和询盘处理界面。
- Consumes: Task 3 与 Task 4 的管理 API。

- [ ] **Step 1: 编写后台失败测试**

  测试覆盖未登录跳转、登录错误展示、分类 Slug 冲突、商品必填校验、多图排序、推荐开关、发布状态、询盘状态与备注保存。

- [ ] **Step 2: 运行测试确认后台页面不存在**

  运行 `npm test -- --run tests/admin.test.ts`，确认因后台路由和服务缺失而失败。

- [ ] **Step 3: 实现后台路由与表单**

  后台采用独立布局；会话仅通过 HttpOnly Cookie 传递；表单错误与控件关联；保存成功后重新读取服务端结果，禁止只修改本地状态假装保存成功。

- [ ] **Step 4: 运行后台测试**

  再次运行指定测试，确认认证守卫、分类、商品、上传和询盘操作通过。

### Task 7: SEO、合规基线与完整验证

**Files:**
- Create: `frontend\server\routes\sitemap.xml.ts`
- Create: `frontend\public\robots.txt`
- Create: `frontend\components\privacy\CookieConsent.vue`
- Create: `frontend\utils\productStructuredData.ts`
- Test: `frontend\tests\seo.test.ts`
- Modify: `README.md`
- Modify: `frontend\README.md`

**Interfaces:**
- Produces: Sitemap、Robots、Canonical、Open Graph、Product JSON-LD 和可撤回 Cookie 偏好。
- Consumes: 已发布商品目录与站点公开 URL 配置。

- [ ] **Step 1: 编写 SEO 与 Cookie 失败测试**

  断言商品详情生成与页面内容一致的 Product JSON-LD；Sitemap 仅包含公共静态页和已发布商品；分析脚本在用户同意前不加载，拒绝与接受同等容易，偏好可从页脚重新打开并撤回。

- [ ] **Step 2: 运行测试确认能力不存在**

  运行 `npm test -- --run tests/seo.test.ts`，确认缺少结构化数据、Sitemap 或 Cookie 组件导致失败。

- [ ] **Step 3: 实现 SEO 与合规基础能力**

  商品结构化数据只输出页面真实拥有的名称、图片、SKU、品牌和描述，不虚构价格、库存或评分；隐私页面从每个公共页面页脚可达；非必要分析 Cookie 必须在同意后加载。

- [ ] **Step 4: 运行全部自动化测试**

  前端运行 `npm test -- --run` 和 `npm run build`；后端使用测试配置运行 `mvnw.cmd test`。任何失败必须修复并重新执行对应完整命令。

- [ ] **Step 5: 核对任务边界与文档**

  检查实际文件只覆盖本计划功能，没有购物车、支付、订单、库存、会员和多语言；README 记录真实实现入口、运行配置和验证命令，不保留预算平台或其它项目内容。

- [ ] **Step 6: 记录未完成的外部验证**

  若缺少 MySQL 测试连接、S3 凭据、域名或正式商品资料，逐项记录未验证内容和风险。按项目当前约定不执行 Codex 内置浏览器端到端验证，不把该项作为交付阻塞。

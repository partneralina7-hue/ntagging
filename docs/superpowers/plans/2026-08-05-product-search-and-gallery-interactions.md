# Product Search and Gallery Interactions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 修复商品页筛选结果复用旧缓存的问题，并为商品详情提供可选择、可放大、可键盘操作的图片图库。

**Architecture:** 商品搜索继续复用现有公共目录 API，并将公共与后台 `$fetch.query` 改为传输层可序列化的普通对象；商品页继续以 URL 作为筛选真相源并在路由变化时刷新。详情页新增单一职责 `ProductGallery` 组件，复用现有 `ProductImage` 的加载失败占位能力，不改商品数据模型。

**Tech Stack:** Nuxt 3、Vue 3、TypeScript、Vitest、现有 CSS；不新增依赖。

## Global Constraints

- 公共站点保持英文，不增加价格、购物车或交易能力。
- 不新增后端接口、数据库表或字段。
- 使用 Windows PowerShell 命令并以 UTF-8 读写中文文件。
- 按项目约定不执行内置浏览器测试，以真实 API、Nuxt 组件测试、全量测试和生产构建作为证据。

---

### Task 1: 商品搜索查询传输修复

**Files:**
- Modify: `frontend/pages/products/index.vue`
- Modify: `frontend/services/catalog.ts`
- Modify: `frontend/services/admin.ts`
- Test: `frontend/tests/catalog-service.test.ts`
- Test: `frontend/tests/admin-service.test.ts`
- Test: `frontend/tests/product-search-page.nuxt.test.ts`

**Interfaces:**
- Consumes: `ProductFilters`、后台筛选对象与现有 `$fetch`。
- Produces: 可由 `ufo.withQuery` 序列化的普通查询对象，以及提交搜索后更新结果的页面交互。

- [ ] **Step 1: 写入失败回归测试**

让服务测试通过项目现有 `ufo.withQuery` 处理查询选项，并让页面测试从空筛选提交 `keyword=UHF` 后断言第二次 API 参数及最终 DOM。

- [ ] **Step 2: 运行测试并确认旧实现失败**

Run: `npm test -- --run tests/catalog-service.test.ts tests/admin-service.test.ts tests/product-search-page.nuxt.test.ts`

Expected: FAIL，旧 `URLSearchParams` 经真实序列化后没有查询串。

- [ ] **Step 3: 修正查询参数序列化**

将公共及后台查询改为 `Record<string, string>`；保留 URL 为筛选真相源及现有分页行为。

- [ ] **Step 4: 运行针对性测试**

Run: `npm test -- --run tests/catalog-service.test.ts tests/admin-service.test.ts tests/product-search-page.nuxt.test.ts`

Expected: PASS。

### Task 2: 可访问商品图库与放大预览

**Files:**
- Create: `frontend/components/catalog/ProductGallery.vue`
- Modify: `frontend/pages/products/[slug].vue`
- Modify: `frontend/assets/css/main.css`
- Test: `frontend/tests/public-components.nuxt.test.ts`
- Test: `frontend/tests/public-pages.nuxt.test.ts`

**Interfaces:**
- Consumes: `mainImageUrl: string | null`、`galleryImages: string[]`、`name: string`。
- Produces: 主图切换、缩略图选择、放大按钮、模态大图、Escape/左右方向键与前后图按钮。

- [ ] **Step 1: 写入失败组件测试**

挂载期望的 `ProductGallery`，断言缩略图切换主图、放大按钮打开 `role=dialog`、方向键切换及 Escape 关闭。

- [ ] **Step 2: 运行测试并确认组件缺失而失败**

Run: `npm test -- --run tests/public-components.nuxt.test.ts`

Expected: FAIL，`ProductGallery.vue` 尚不存在。

- [ ] **Step 3: 实现最小图库组件并接入详情页**

图库去重非空 URL；无图片时继续显示现有占位图。有图时支持缩略图、放大图标、遮罩关闭、显式关闭、前后图和键盘操作，并在关闭后恢复触发按钮焦点。

- [ ] **Step 4: 添加响应式样式**

复用现有颜色与按钮体系；桌面端显示放大悬浮提示，移动端保证控制按钮有足够点击面积，模态图片不超出视口。

- [ ] **Step 5: 运行针对性测试**

Run: `npm test -- --run tests/public-components.nuxt.test.ts tests/public-pages.nuxt.test.ts`

Expected: PASS。

### Task 3: 完整验证与提交

**Files:**
- Verify: `frontend/**/*`
- Verify: `README.md`

**Interfaces:**
- Consumes: Task 1 和 Task 2 的完整变更。
- Produces: 可构建、无依赖漏洞、工作区仅含本次范围文件的提交。

- [ ] **Step 1: 运行前端全量测试**

Run: `npm test -- --run`

Expected: 所有测试通过。

- [ ] **Step 2: 运行生产构建与依赖审计**

Run: `npm run build`

Run: `npm audit --audit-level=high`

Expected: 构建退出码 0，审计 0 漏洞。

- [ ] **Step 3: 使用本地真实接口复核搜索结果**

请求 `/products?keyword=UHF` 和 `/api/products?keyword=UHF`，确认页面与 API 都只显示匹配结果；复核商品详情与后台入口仍为 HTTP 200。

- [ ] **Step 4: 检查影响边界并提交**

Run: `git diff --check`

Run: `git status --short`

按项目提交规范精确暂存本次文件并创建 Commit，不推送。

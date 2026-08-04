import { defineNuxtConfig } from 'nuxt/config'
import { normalizeSiteUrl } from './utils/seo'

/**
 * Nuxt 的基础运行配置：首期公共官网需要服务端渲染，浏览器请求默认通过同源 /api 代理地址发送。
 */
export default defineNuxtConfig({
  ssr: true,
  routeRules: {
    '/**': {
      headers: {
        'x-content-type-options': 'nosniff',
        'x-frame-options': 'DENY',
        'referrer-policy': 'strict-origin-when-cross-origin',
        'permissions-policy': 'camera=(), microphone=(), geolocation=()'
      }
    },
    // 管理页面依赖浏览器 HttpOnly Session；关闭 SSR 避免服务端错误转发或遗漏管理员 Cookie。
    '/admin/**': {
      ssr: false,
      headers: {
        // 管理页面是客户端渲染，必须由 HTTP 响应头提供不依赖 HTML 的索引禁令。
        'x-robots-tag': 'noindex, nofollow'
      }
    }
  },
  css: ['~/assets/css/main.css'],
  app: {
    head: {
      title: 'ntagging',
      htmlAttrs: {
        lang: 'en'
      }
    }
  },
  runtimeConfig: {
    apiBaseInternal: process.env.NUXT_API_BASE_INTERNAL ?? 'http://localhost:8080/api',
    public: {
      apiBase: process.env.NUXT_PUBLIC_API_BASE ?? '/api',
      siteUrl: normalizeSiteUrl(process.env.NUXT_PUBLIC_SITE_URL)
    }
  }
})

import { defineNuxtConfig } from 'nuxt/config'

/**
 * Nuxt 的基础运行配置：首期公共官网需要服务端渲染，浏览器请求默认通过同源 /api 代理地址发送。
 */
export default defineNuxtConfig({
  ssr: true,
  routeRules: {
    // 管理页面依赖浏览器 HttpOnly Session；关闭 SSR 避免服务端错误转发或遗漏管理员 Cookie。
    '/admin/**': { ssr: false }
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
      apiBase: process.env.NUXT_PUBLIC_API_BASE ?? '/api'
    }
  }
})

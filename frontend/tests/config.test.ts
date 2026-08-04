import { describe, expect, it } from 'vitest'
import nuxtConfig from '../nuxt.config'

/**
 * 该测试锁定 Task 1 的最小 Nuxt 工程契约，避免后续任务意外关闭 SSR 或改变公开 API 前缀。
 */
describe('Nuxt 基础配置', () => {
  it('启用 SSR，并提供默认公开 API 前缀和品牌标题', () => {
    expect(nuxtConfig.ssr).toBe(true)
    expect(nuxtConfig.runtimeConfig.public.apiBase).toBe('/api')
    expect(nuxtConfig.app.head.title).toContain('ntagging')
  })
})

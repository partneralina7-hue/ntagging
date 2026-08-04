import { afterEach, describe, expect, it, vi } from 'vitest'

const originalApiBase = process.env.NUXT_PUBLIC_API_BASE
const originalInternalApiBase = process.env.NUXT_API_BASE_INTERNAL

/**
 * 每次导入前清空 Nuxt 配置模块缓存，确保断言读取的是当前测试环境变量，而不是前一个用例的结果。
 */
async function loadNuxtConfig() {
  vi.resetModules()
  return (await import('../nuxt.config')).default
}

afterEach(() => {
  if (originalApiBase === undefined) {
    delete process.env.NUXT_PUBLIC_API_BASE
  } else {
    process.env.NUXT_PUBLIC_API_BASE = originalApiBase
  }
  if (originalInternalApiBase === undefined) {
    delete process.env.NUXT_API_BASE_INTERNAL
  } else {
    process.env.NUXT_API_BASE_INTERNAL = originalInternalApiBase
  }
  vi.resetModules()
})

/**
 * 该测试锁定 Task 1 的最小 Nuxt 工程契约，避免后续任务意外关闭 SSR 或改变公开 API 前缀。
 */
describe('Nuxt 基础配置', () => {
  it('在未设置公开 API 环境变量时启用 SSR 并使用默认值', async () => {
    delete process.env.NUXT_PUBLIC_API_BASE
    delete process.env.NUXT_API_BASE_INTERNAL
    const nuxtConfig = await loadNuxtConfig()

    expect(nuxtConfig.ssr).toBe(true)
    expect(nuxtConfig.runtimeConfig.public.apiBase).toBe('/api')
    expect(nuxtConfig.runtimeConfig.apiBaseInternal).toBe('http://localhost:8080/api')
    expect(nuxtConfig.app.head.title).toContain('ntagging')
  })

  it('使用明确设置的公开 API 环境变量', async () => {
    process.env.NUXT_PUBLIC_API_BASE = 'https://api.ntagging.test'
    const nuxtConfig = await loadNuxtConfig()

    expect(nuxtConfig.runtimeConfig.public.apiBase).toBe('https://api.ntagging.test')
  })

  it('使用明确设置的服务端内部 API 环境变量', async () => {
    process.env.NUXT_API_BASE_INTERNAL = 'http://backend.internal/api'
    const nuxtConfig = await loadNuxtConfig()

    expect(nuxtConfig.runtimeConfig.apiBaseInternal).toBe('http://backend.internal/api')
  })
})

import { fileURLToPath } from 'node:url'

import { defineVitestProject } from '@nuxt/test-utils/config'
import { defineConfig } from 'vitest/config'

const rootDir = fileURLToPath(new URL('.', import.meta.url))

/**
 * 把快速纯函数测试与需要 Nuxt 注入的真实组件测试都纳入默认 `npm test -- --run`。
 * 显式 projects 也避免 @nuxt/test-utils 兼容层只发现 `.nuxt.test` 而漏跑普通测试。
 */
export default defineConfig(async () => ({
  test: {
    projects: [
      {
        test: {
          name: 'unit',
          environment: 'node',
          include: ['tests/**/*.test.ts'],
          exclude: ['tests/**/*.nuxt.test.ts']
        }
      },
      await defineVitestProject({
        test: {
          name: 'nuxt',
          include: ['tests/**/*.nuxt.test.ts'],
          environmentOptions: {
            nuxt: { rootDir, domEnvironment: 'jsdom' }
          }
        }
      })
    ]
  }
}))

// @vitest-environment nuxt
import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const getSession = vi.fn()
const navigateToMock = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => navigateToMock)
vi.mock('../services/admin', () => ({ useAdminService: () => ({ getSession }) }))

import adminAuth from '../middleware/admin-auth'

describe('后台认证守卫', () => {
  beforeEach(() => { getSession.mockReset(); navigateToMock.mockReset() })

  it('未登录时携带编码后的站内原路径跳转登录', async () => {
    getSession.mockRejectedValue({ statusCode: 401 })
    await adminAuth({ fullPath: '/admin/products?published=false' } as never, {} as never)
    expect(getSession).toHaveBeenCalledWith({ redirectOnUnauthorized: false })
    expect(navigateToMock).toHaveBeenCalledWith('/admin/login?redirect=%2Fadmin%2Fproducts%3Fpublished%3Dfalse', { replace: true })
  })

  it('已登录时允许继续且不会跳转', async () => {
    getSession.mockResolvedValue({ username: 'admin' })
    await adminAuth({ fullPath: '/admin/categories' } as never, {} as never)
    expect(getSession).toHaveBeenCalledWith({ redirectOnUnauthorized: false })
    expect(navigateToMock).not.toHaveBeenCalled()
  })

  it('非 401 错误继续抛出，避免把服务故障伪装成未登录', async () => {
    const failure = { statusCode: 503, message: 'Service unavailable' }
    getSession.mockRejectedValue(failure)
    await expect(adminAuth({ fullPath: '/admin/inquiries' } as never, {} as never)).rejects.toBe(failure)
    expect(navigateToMock).not.toHaveBeenCalled()
  })
})
